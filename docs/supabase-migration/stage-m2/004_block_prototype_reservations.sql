-- =============================================================================
-- Migration Patch (NOT EXECUTED IN PRODUCTION — review before applying)
-- Target: Supabase PostgreSQL 17 (Project: tdiynosmwyymepalvvdn)
-- Purpose: Reject live reservations targeting prototype pharmacies
--          (pharmacies.is_prototype = TRUE), whose owner accounts cannot log in.
--          This guarantees no orphaned PENDING reservations can be created.
-- =============================================================================

CREATE OR REPLACE FUNCTION public.rpc_create_reservation(
    p_customer_id INTEGER,
    p_pharmacy_id INTEGER,
    p_items JSONB
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public, pg_temp
AS $$
DECLARE
    v_res_id INTEGER;
    v_created TIMESTAMPTZ;
    v_updated TIMESTAMPTZ;
    v_is_prototype BOOLEAN;
    v_elem JSONB;
    v_raw_med TEXT;
    v_raw_qty TEXT;
    v_med_big BIGINT;
    v_qty_big BIGINT;
    v_item RECORD;
    v_price NUMERIC(10, 2);
BEGIN
    IF p_customer_id IS NULL OR p_customer_id <= 0 OR p_pharmacy_id IS NULL OR p_pharmacy_id <= 0 THEN
        RAISE EXCEPTION 'Customer ID and Pharmacy ID must be positive.' USING ERRCODE = '22023';
    END IF;
    IF p_items IS NULL OR jsonb_typeof(p_items) <> 'array' OR jsonb_array_length(p_items) = 0 THEN
        RAISE EXCEPTION 'Reservation must include at least one item.' USING ERRCODE = '22023';
    END IF;

    PERFORM 1 FROM public.customer_profiles WHERE user_id = p_customer_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Customer account not found.' USING ERRCODE = 'P0002';
    END IF;

    SELECT p.is_prototype INTO v_is_prototype
    FROM public.pharmacies p
    WHERE p.pharmacy_id = p_pharmacy_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Pharmacy not found.' USING ERRCODE = 'P0002';
    END IF;
    IF v_is_prototype THEN
        RAISE EXCEPTION 'This pharmacy is a prototype listing and cannot accept live reservations. Please choose a registered pharmacy.'
            USING ERRCODE = 'P0001';
    END IF;

    -- Validate every input array element before aggregating or inserting
    FOR v_elem IN SELECT value FROM jsonb_array_elements(p_items)
    LOOP
        IF jsonb_typeof(v_elem) <> 'object' THEN
            RAISE EXCEPTION 'Each reservation item must be a JSON object.' USING ERRCODE = '22023';
        END IF;
        v_raw_med := v_elem->>'medicineId';
        v_raw_qty := v_elem->>'quantity';
        IF v_raw_med IS NULL OR v_raw_med !~ '^[0-9]+$'
           OR v_raw_qty IS NULL OR v_raw_qty !~ '^[0-9]+$' THEN
            RAISE EXCEPTION 'Each reservation item must have valid positive integer medicineId and quantity.' USING ERRCODE = '22023';
        END IF;
        v_med_big := v_raw_med::BIGINT;
        v_qty_big := v_raw_qty::BIGINT;
        IF v_med_big <= 0 OR v_med_big > 2147483647 OR v_qty_big <= 0 OR v_qty_big > 2147483647 THEN
            RAISE EXCEPTION 'Reservation medicineId and quantity must be between 1 and 2147483647.' USING ERRCODE = '22023';
        END IF;
    END LOOP;

    INSERT INTO public.reservations (customer_id, pharmacy_id, status, created_at, updated_at)
    VALUES (p_customer_id, p_pharmacy_id, 'PENDING', NOW(), NOW())
    RETURNING reservation_id, created_at, updated_at INTO v_res_id, v_created, v_updated;

    FOR v_item IN
        SELECT (elem->>'medicineId')::INTEGER AS med_id,
               SUM((elem->>'quantity')::BIGINT) AS total_qty
        FROM jsonb_array_elements(p_items) AS elem
        GROUP BY (elem->>'medicineId')::INTEGER
        ORDER BY (elem->>'medicineId')::INTEGER ASC
    LOOP
        IF v_item.total_qty IS NULL OR v_item.total_qty <= 0 OR v_item.total_qty > 2147483647 THEN
            RAISE EXCEPTION 'Combined reservation quantity exceeds the allowed INTEGER limit (2147483647).' USING ERRCODE = '22023';
        END IF;

        SELECT i.price INTO v_price
        FROM public.inventory i
        WHERE i.pharmacy_id = p_pharmacy_id AND i.medicine_id = v_item.med_id;

        IF NOT FOUND THEN
            RAISE EXCEPTION 'Medicine ID % is not stocked by pharmacy ID %.', v_item.med_id, p_pharmacy_id
                USING ERRCODE = '22023';
        END IF;

        INSERT INTO public.reservation_items (reservation_id, medicine_id, quantity, unit_price)
        VALUES (v_res_id, v_item.med_id, v_item.total_qty::INTEGER, v_price);
    END LOOP;

    RETURN (
        SELECT jsonb_build_object(
            'reservationId', r.reservation_id,
            'customerId', r.customer_id,
            'pharmacyId', r.pharmacy_id,
            'status', r.status,
            'createdAt', r.created_at,
            'updatedAt', r.updated_at,
            'items', COALESCE((
                SELECT jsonb_agg(jsonb_build_object(
                    'itemId', ri.item_id,
                    'medicineId', ri.medicine_id,
                    'quantity', ri.quantity,
                    'unitPrice', ri.unit_price,
                    'totalPrice', (ri.unit_price * ri.quantity)
                ) ORDER BY ri.item_id)
                FROM public.reservation_items ri WHERE ri.reservation_id = r.reservation_id
            ), '[]'::jsonb)
        )
        FROM public.reservations r WHERE r.reservation_id = v_res_id
    );
END;
$$;

REVOKE ALL ON FUNCTION public.rpc_create_reservation(INTEGER, INTEGER, JSONB) FROM PUBLIC, anon, authenticated;
GRANT EXECUTE ON FUNCTION public.rpc_create_reservation(INTEGER, INTEGER, JSONB) TO service_role;

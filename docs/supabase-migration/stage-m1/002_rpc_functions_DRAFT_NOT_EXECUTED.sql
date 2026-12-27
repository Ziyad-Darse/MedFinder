-- =============================================================================
-- DRAFT ONLY — NOT EXECUTED IN PRODUCTION (Stage M1 Preparation)
-- Target: Supabase PostgreSQL 17 (Project: tdiynosmwyymepalvvdn)
-- =============================================================================

-- 1. Register Customer
CREATE OR REPLACE FUNCTION public.rpc_register_customer(
    p_username TEXT,
    p_email TEXT,
    p_password_hash TEXT,
    p_phone_number TEXT,
    p_address TEXT
)
RETURNS TABLE (
    user_id INTEGER,
    username VARCHAR,
    email VARCHAR,
    role VARCHAR,
    phone_number VARCHAR,
    address VARCHAR
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public, pg_temp
AS $$
DECLARE
    v_user_id INTEGER;
    v_username TEXT := TRIM(COALESCE(p_username, ''));
    v_email TEXT := TRIM(COALESCE(p_email, ''));
    v_phone TEXT := TRIM(COALESCE(p_phone_number, ''));
    v_addr TEXT := TRIM(COALESCE(p_address, ''));
BEGIN
    IF v_username = '' OR v_email = '' OR POSITION('@' IN v_email) = 0
       OR COALESCE(p_password_hash, '') NOT LIKE 'pbkdf2_sha256$%'
       OR v_phone = '' OR v_addr = '' THEN
        RAISE EXCEPTION 'Invalid customer registration parameters.' USING ERRCODE = '22023';
    END IF;

    INSERT INTO public.users (username, email, password_hash, role, is_prototype)
    VALUES (v_username, v_email, p_password_hash, 'CUSTOMER', FALSE)
    RETURNING users.user_id INTO v_user_id;

    INSERT INTO public.customer_profiles (user_id, role, phone_number, address)
    VALUES (v_user_id, 'CUSTOMER', v_phone, v_addr);

    RETURN QUERY
    SELECT u.user_id, u.username, u.email, u.role, cp.phone_number, cp.address
    FROM public.users u
    JOIN public.customer_profiles cp ON cp.user_id = u.user_id
    WHERE u.user_id = v_user_id;
END;
$$;

-- 2. Register Pharmacy
CREATE OR REPLACE FUNCTION public.rpc_register_pharmacy(
    p_username TEXT,
    p_login_email TEXT,
    p_password_hash TEXT,
    p_pharmacy_name TEXT,
    p_address TEXT,
    p_phone_number TEXT,
    p_contact_email TEXT,
    p_opening_hours TEXT
)
RETURNS TABLE (
    user_id INTEGER,
    username VARCHAR,
    email VARCHAR,
    role VARCHAR,
    pharmacy_id INTEGER,
    pharmacy_name VARCHAR
)
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public, pg_temp
AS $$
DECLARE
    v_user_id INTEGER;
    v_pharmacy_id INTEGER;
BEGIN
    IF TRIM(COALESCE(p_username, '')) = ''
       OR TRIM(COALESCE(p_login_email, '')) = '' OR POSITION('@' IN p_login_email) = 0
       OR COALESCE(p_password_hash, '') NOT LIKE 'pbkdf2_sha256$%'
       OR TRIM(COALESCE(p_pharmacy_name, '')) = ''
       OR TRIM(COALESCE(p_address, '')) = ''
       OR TRIM(COALESCE(p_phone_number, '')) = ''
       OR TRIM(COALESCE(p_contact_email, '')) = '' OR POSITION('@' IN p_contact_email) = 0
       OR TRIM(COALESCE(p_opening_hours, '')) = '' THEN
        RAISE EXCEPTION 'Invalid pharmacy registration parameters.' USING ERRCODE = '22023';
    END IF;

    INSERT INTO public.users (username, email, password_hash, role, is_prototype)
    VALUES (TRIM(p_username), TRIM(p_login_email), p_password_hash, 'PHARMACY', FALSE)
    RETURNING users.user_id INTO v_user_id;

    INSERT INTO public.pharmacies (user_id, role, pharmacy_name, address, phone_number, email, opening_hours, is_prototype)
    VALUES (v_user_id, 'PHARMACY', TRIM(p_pharmacy_name), TRIM(p_address),
            TRIM(p_phone_number), TRIM(p_contact_email), TRIM(p_opening_hours), FALSE)
    RETURNING pharmacies.pharmacy_id INTO v_pharmacy_id;

    RETURN QUERY
    SELECT u.user_id, u.username, u.email, u.role, p.pharmacy_id, p.pharmacy_name
    FROM public.users u
    JOIN public.pharmacies p ON p.user_id = u.user_id
    WHERE u.user_id = v_user_id;
END;
$$;

-- 3. Create Reservation (merges duplicate medicineIds, snapshots unit_price)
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

    PERFORM 1 FROM public.pharmacies WHERE pharmacy_id = p_pharmacy_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Pharmacy not found.' USING ERRCODE = 'P0002';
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

-- 4. Approve Reservation (FOR UPDATE on reservation + inventory ordered by medicine_id ASC)
CREATE OR REPLACE FUNCTION public.rpc_approve_reservation(
    p_reservation_id INTEGER,
    p_owner_user_id INTEGER
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public, pg_temp
AS $$
DECLARE
    v_pharmacy_id INTEGER;
    v_res_pharmacy_id INTEGER;
    v_status VARCHAR;
    v_item_count INTEGER := 0;
    v_avail INTEGER;
    v_row RECORD;
BEGIN
    SELECT p.pharmacy_id INTO v_pharmacy_id
    FROM public.pharmacies p WHERE p.user_id = p_owner_user_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Pharmacy account not found.' USING ERRCODE = '42501';
    END IF;

    SELECT r.status, r.pharmacy_id INTO v_status, v_res_pharmacy_id
    FROM public.reservations r
    WHERE r.reservation_id = p_reservation_id
    FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Reservation not found.' USING ERRCODE = 'P0002';
    END IF;
    IF v_res_pharmacy_id <> v_pharmacy_id THEN
        RAISE EXCEPTION 'Reservation does not belong to this pharmacy.' USING ERRCODE = '42501';
    END IF;
    IF v_status <> 'PENDING' THEN
        RAISE EXCEPTION 'Only PENDING reservations can be approved.' USING ERRCODE = 'P0001';
    END IF;

    -- Lock inventory rows strictly in ascending medicine_id order (deadlock prevention)
    FOR v_row IN
        SELECT ri.medicine_id, ri.quantity
        FROM public.reservation_items ri
        WHERE ri.reservation_id = p_reservation_id
        ORDER BY ri.medicine_id ASC
    LOOP
        v_item_count := v_item_count + 1;

        SELECT i.quantity_available INTO v_avail
        FROM public.inventory i
        WHERE i.pharmacy_id = v_pharmacy_id AND i.medicine_id = v_row.medicine_id
        FOR UPDATE;

        IF NOT FOUND THEN
            RAISE EXCEPTION 'Medicine ID % is missing from pharmacy inventory.', v_row.medicine_id
                USING ERRCODE = 'P0001';
        END IF;
        IF v_avail < v_row.quantity THEN
            RAISE EXCEPTION 'Insufficient stock for medicine ID %.', v_row.medicine_id
                USING ERRCODE = 'P0001';
        END IF;

        UPDATE public.inventory
        SET quantity_available = quantity_available - v_row.quantity,
            updated_at = NOW()
        WHERE pharmacy_id = v_pharmacy_id AND medicine_id = v_row.medicine_id;
    END LOOP;

    IF v_item_count = 0 THEN
        RAISE EXCEPTION 'Reservation has no items to approve.' USING ERRCODE = 'P0001';
    END IF;

    UPDATE public.reservations
    SET status = 'APPROVED', updated_at = NOW()
    WHERE reservation_id = p_reservation_id;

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
        FROM public.reservations r WHERE r.reservation_id = p_reservation_id
    );
END;
$$;

-- 5. Reject Reservation
CREATE OR REPLACE FUNCTION public.rpc_reject_reservation(
    p_reservation_id INTEGER,
    p_owner_user_id INTEGER
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public, pg_temp
AS $$
DECLARE
    v_pharmacy_id INTEGER;
    v_res_pharmacy_id INTEGER;
    v_status VARCHAR;
BEGIN
    SELECT p.pharmacy_id INTO v_pharmacy_id
    FROM public.pharmacies p WHERE p.user_id = p_owner_user_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Pharmacy account not found.' USING ERRCODE = '42501';
    END IF;

    SELECT r.status, r.pharmacy_id INTO v_status, v_res_pharmacy_id
    FROM public.reservations r WHERE r.reservation_id = p_reservation_id FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Reservation not found.' USING ERRCODE = 'P0002';
    END IF;
    IF v_res_pharmacy_id <> v_pharmacy_id THEN
        RAISE EXCEPTION 'Reservation does not belong to this pharmacy.' USING ERRCODE = '42501';
    END IF;
    IF v_status <> 'PENDING' THEN
        RAISE EXCEPTION 'Only PENDING reservations can be rejected.' USING ERRCODE = 'P0001';
    END IF;

    UPDATE public.reservations SET status = 'REJECTED', updated_at = NOW() WHERE reservation_id = p_reservation_id;

    RETURN (
        SELECT jsonb_build_object(
            'reservationId', r.reservation_id, 'customerId', r.customer_id,
            'pharmacyId', r.pharmacy_id, 'status', r.status,
            'createdAt', r.created_at, 'updatedAt', r.updated_at,
            'items', COALESCE((
                SELECT jsonb_agg(jsonb_build_object(
                    'itemId', ri.item_id, 'medicineId', ri.medicine_id,
                    'quantity', ri.quantity, 'unitPrice', ri.unit_price,
                    'totalPrice', (ri.unit_price * ri.quantity)
                ) ORDER BY ri.item_id)
                FROM public.reservation_items ri WHERE ri.reservation_id = r.reservation_id
            ), '[]'::jsonb)
        )
        FROM public.reservations r WHERE r.reservation_id = p_reservation_id
    );
END;
$$;

-- 6. Cancel Reservation
CREATE OR REPLACE FUNCTION public.rpc_cancel_reservation(
    p_reservation_id INTEGER,
    p_customer_id INTEGER
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = pg_catalog, public, pg_temp
AS $$
DECLARE
    v_res_customer_id INTEGER;
    v_status VARCHAR;
BEGIN
    SELECT r.status, r.customer_id INTO v_status, v_res_customer_id
    FROM public.reservations r WHERE r.reservation_id = p_reservation_id FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Reservation not found.' USING ERRCODE = 'P0002';
    END IF;
    IF v_res_customer_id <> p_customer_id THEN
        RAISE EXCEPTION 'Reservation does not belong to this customer.' USING ERRCODE = '42501';
    END IF;
    IF v_status <> 'PENDING' THEN
        RAISE EXCEPTION 'Only PENDING reservations can be cancelled.' USING ERRCODE = 'P0001';
    END IF;

    UPDATE public.reservations SET status = 'CANCELLED', updated_at = NOW() WHERE reservation_id = p_reservation_id;

    RETURN (
        SELECT jsonb_build_object(
            'reservationId', r.reservation_id, 'customerId', r.customer_id,
            'pharmacyId', r.pharmacy_id, 'status', r.status,
            'createdAt', r.created_at, 'updatedAt', r.updated_at,
            'items', COALESCE((
                SELECT jsonb_agg(jsonb_build_object(
                    'itemId', ri.item_id, 'medicineId', ri.medicine_id,
                    'quantity', ri.quantity, 'unitPrice', ri.unit_price,
                    'totalPrice', (ri.unit_price * ri.quantity)
                ) ORDER BY ri.item_id)
                FROM public.reservation_items ri WHERE ri.reservation_id = r.reservation_id
            ), '[]'::jsonb)
        )
        FROM public.reservations r WHERE r.reservation_id = p_reservation_id
    );
END;
$$;

-- 7. Nearby Haversine Medicine Search
CREATE OR REPLACE FUNCTION public.rpc_search_nearby_medicines(
    p_medicine_name TEXT,
    p_latitude DOUBLE PRECISION,
    p_longitude DOUBLE PRECISION,
    p_radius_km DOUBLE PRECISION DEFAULT NULL
)
RETURNS TABLE (
    medicine_id INTEGER,
    medicine_name VARCHAR,
    description TEXT,
    category VARCHAR,
    manufacturer VARCHAR,
    pharmacy_id INTEGER,
    pharmacy_name VARCHAR,
    pharmacy_address VARCHAR,
    pharmacy_phone VARCHAR,
    price NUMERIC,
    available_quantity INTEGER,
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    distance_km DOUBLE PRECISION,
    is_prototype BOOLEAN,
    is_estimated BOOLEAN
)
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = pg_catalog, public, pg_temp
AS $$
BEGIN
    IF p_latitude IS NULL OR NOT (p_latitude >= -90.0 AND p_latitude <= 90.0) THEN
        RAISE EXCEPTION 'Latitude must be between -90 and 90.' USING ERRCODE = '22023';
    END IF;
    IF p_longitude IS NULL OR NOT (p_longitude >= -180.0 AND p_longitude <= 180.0) THEN
        RAISE EXCEPTION 'Longitude must be between -180 and 180.' USING ERRCODE = '22023';
    END IF;
    IF p_radius_km IS NOT NULL AND NOT (
        p_radius_km > 0.0
        AND p_radius_km <> 'Infinity'::double precision
        AND p_radius_km <> 'NaN'::double precision
    ) THEN
        RAISE EXCEPTION 'Radius must be positive.' USING ERRCODE = '22023';
    END IF;
    IF TRIM(COALESCE(p_medicine_name, '')) = '' THEN
        RETURN;
    END IF;

    RETURN QUERY
    WITH calc AS (
        SELECT m.medicine_id, m.medicine_name, m.description, m.category, m.manufacturer,
               p.pharmacy_id, p.pharmacy_name, p.address AS pharmacy_address, p.phone_number AS pharmacy_phone,
               i.price, i.quantity_available AS available_quantity,
               p.latitude, p.longitude,
               ROUND((
                   6371.0 * 2.0 * ATAN2(
                       SQRT(LEAST(1.0,
                           POWER(SIN(RADIANS(p.latitude - p_latitude) / 2.0), 2)
                           + COS(RADIANS(p_latitude)) * COS(RADIANS(p.latitude))
                           * POWER(SIN(RADIANS(p.longitude - p_longitude) / 2.0), 2)
                       )),
                       SQRT(GREATEST(0.0, 1.0 - LEAST(1.0,
                           POWER(SIN(RADIANS(p.latitude - p_latitude) / 2.0), 2)
                           + COS(RADIANS(p_latitude)) * COS(RADIANS(p.latitude))
                           * POWER(SIN(RADIANS(p.longitude - p_longitude) / 2.0), 2)
                       )))
                   )
               )::NUMERIC, 3)::DOUBLE PRECISION AS distance_km,
               p.is_prototype, i.is_estimated
        FROM public.inventory i
        JOIN public.medicines m ON i.medicine_id = m.medicine_id
        JOIN public.pharmacies p ON i.pharmacy_id = p.pharmacy_id
        WHERE i.quantity_available > 0
          AND STRPOS(LOWER(m.medicine_name), LOWER(TRIM(p_medicine_name))) > 0
          AND p.latitude IS NOT NULL AND p.longitude IS NOT NULL
    )
    SELECT * FROM calc c
    WHERE p_radius_km IS NULL OR c.distance_km <= p_radius_km
    ORDER BY c.distance_km ASC, c.price ASC, c.pharmacy_name ASC;
END;
$$;

-- Privilege hardening: lock down execution to service_role (Edge Function)
REVOKE ALL ON FUNCTION public.rpc_register_customer(TEXT, TEXT, TEXT, TEXT, TEXT) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.rpc_register_pharmacy(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.rpc_create_reservation(INTEGER, INTEGER, JSONB) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.rpc_approve_reservation(INTEGER, INTEGER) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.rpc_reject_reservation(INTEGER, INTEGER) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.rpc_cancel_reservation(INTEGER, INTEGER) FROM PUBLIC, anon, authenticated;
REVOKE ALL ON FUNCTION public.rpc_search_nearby_medicines(TEXT, DOUBLE PRECISION, DOUBLE PRECISION, DOUBLE PRECISION) FROM PUBLIC, anon, authenticated;

GRANT EXECUTE ON FUNCTION public.rpc_register_customer(TEXT, TEXT, TEXT, TEXT, TEXT) TO service_role;
GRANT EXECUTE ON FUNCTION public.rpc_register_pharmacy(TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT, TEXT) TO service_role;
GRANT EXECUTE ON FUNCTION public.rpc_create_reservation(INTEGER, INTEGER, JSONB) TO service_role;
GRANT EXECUTE ON FUNCTION public.rpc_approve_reservation(INTEGER, INTEGER) TO service_role;
GRANT EXECUTE ON FUNCTION public.rpc_reject_reservation(INTEGER, INTEGER) TO service_role;
GRANT EXECUTE ON FUNCTION public.rpc_cancel_reservation(INTEGER, INTEGER) TO service_role;
GRANT EXECUTE ON FUNCTION public.rpc_search_nearby_medicines(TEXT, DOUBLE PRECISION, DOUBLE PRECISION, DOUBLE PRECISION) TO service_role;

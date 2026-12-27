-- =============================================================================
-- DRAFT ONLY — NOT EXECUTED IN PRODUCTION (Stage M1 Preparation)
-- Target: Supabase PostgreSQL 17 (Project: tdiynosmwyymepalvvdn)
-- Purpose: Enable default-deny RLS and revoke direct anon/authenticated table access.
-- Safe for existing Java JDBC backend because role `postgres` has rolbypassrls = true.
-- =============================================================================

-- 1. Enable RLS on all 7 tables (default-deny for anon and authenticated)
ALTER TABLE public.users             ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.customer_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.pharmacies        ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.medicines         ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.inventory         ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reservations      ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.reservation_items ENABLE ROW LEVEL SECURITY;

-- 2. Revoke default Supabase direct table privileges from anon and authenticated
REVOKE ALL ON TABLE
    public.users,
    public.customer_profiles,
    public.pharmacies,
    public.medicines,
    public.inventory,
    public.reservations,
    public.reservation_items
FROM anon, authenticated;

-- 3. Explicit deny-all policies for clarity (RLS already denies by default when no policy matches)
CREATE POLICY deny_all_users             ON public.users             FOR ALL TO anon, authenticated USING (false) WITH CHECK (false);
CREATE POLICY deny_all_customer_profiles ON public.customer_profiles FOR ALL TO anon, authenticated USING (false) WITH CHECK (false);
CREATE POLICY deny_all_pharmacies        ON public.pharmacies        FOR ALL TO anon, authenticated USING (false) WITH CHECK (false);
CREATE POLICY deny_all_medicines         ON public.medicines         FOR ALL TO anon, authenticated USING (false) WITH CHECK (false);
CREATE POLICY deny_all_inventory         ON public.inventory         FOR ALL TO anon, authenticated USING (false) WITH CHECK (false);
CREATE POLICY deny_all_reservations      ON public.reservations      FOR ALL TO anon, authenticated USING (false) WITH CHECK (false);
CREATE POLICY deny_all_reservation_items ON public.reservation_items FOR ALL TO anon, authenticated USING (false) WITH CHECK (false);

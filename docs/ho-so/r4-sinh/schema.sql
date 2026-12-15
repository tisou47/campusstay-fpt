--
-- PostgreSQL database dump
--

\restrict x5BOv0qsNEEO7Y30VVNPC48YEh4x7A8S0aHk9mWLYVbzcLylQxn9KAPSRg0DHwT

-- Dumped from database version 16.16
-- Dumped by pg_dump version 16.16

SET statement_timeout = 0;
SET lock_timeout = 0;
SET idle_in_transaction_session_timeout = 0;
SET client_encoding = 'UTF8';
SET standard_conforming_strings = on;
SELECT pg_catalog.set_config('search_path', '', false);
SET check_function_bodies = false;
SET xmloption = content;
SET client_min_messages = warning;
SET row_security = off;

--
-- Name: audit_log_append_only(); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.audit_log_append_only() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
BEGIN
    RAISE EXCEPTION 'Nhật ký kiểm toán chỉ được thêm, không được sửa hoặc xóa';
END $$;


--
-- Name: audit_log_hash(bigint, timestamp with time zone, bigint, text, text, text, text, jsonb, jsonb, text, text); Type: FUNCTION; Schema: public; Owner: -
--

CREATE FUNCTION public.audit_log_hash(p_id bigint, p_at timestamp with time zone, p_actor bigint, p_roles text, p_action text, p_type text, p_target text, p_before jsonb, p_after jsonb, p_reason text, p_prev text) RETURNS text
    LANGUAGE sql STABLE
    AS $$
    SELECT encode(sha256(convert_to(
        jsonb_build_array(p_id, extract(epoch FROM p_at) * 1000000, p_actor, p_roles, p_action, p_type, p_target,
                          p_before, p_after, p_reason)::text || p_prev, 'UTF8')), 'hex')
$$;


SET default_tablespace = '';

SET default_table_access_method = heap;

--
-- Name: academic_terms; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.academic_terms (
    id bigint NOT NULL,
    season character varying(10) NOT NULL,
    year integer NOT NULL,
    code character varying(20) NOT NULL,
    name character varying(50) NOT NULL,
    start_date date NOT NULL,
    end_date date NOT NULL,
    renewal_open_at timestamp with time zone,
    renewal_close_at timestamp with time zone,
    registration_open_at timestamp with time zone,
    registration_close_at timestamp with time zone,
    status character varying(10) DEFAULT 'DRAFT'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by bigint,
    CONSTRAINT academic_terms_season_check CHECK (((season)::text = ANY ((ARRAY['SPRING'::character varying, 'SUMMER'::character varying, 'FALL'::character varying])::text[]))),
    CONSTRAINT academic_terms_status_check CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'OPEN'::character varying, 'ACTIVE'::character varying, 'CLOSED'::character varying])::text[]))),
    CONSTRAINT academic_terms_year_check CHECK (((year >= 2020) AND (year <= 2100)))
);


--
-- Name: academic_terms_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.academic_terms_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: academic_terms_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.academic_terms_id_seq OWNED BY public.academic_terms.id;


--
-- Name: ai_explanations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.ai_explanations (
    hash character(64) NOT NULL,
    model character varying(100) NOT NULL,
    result jsonb NOT NULL,
    input_tokens bigint NOT NULL,
    output_tokens bigint NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: allocation_batches; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.allocation_batches (
    id bigint NOT NULL,
    term_id bigint NOT NULL,
    room_type_id bigint,
    gender character varying(10),
    options jsonb NOT NULL,
    status character varying(10) NOT NULL,
    snapshot_hash character varying(64) NOT NULL,
    result jsonb NOT NULL,
    created_by bigint,
    created_at timestamp with time zone NOT NULL,
    committed_by bigint,
    committed_at timestamp with time zone,
    CONSTRAINT allocation_batches_gender_check CHECK (((gender)::text = ANY ((ARRAY['MALE'::character varying, 'FEMALE'::character varying])::text[]))),
    CONSTRAINT allocation_batches_status_check CHECK (((status)::text = ANY ((ARRAY['PREVIEW'::character varying, 'COMMITTED'::character varying, 'DISCARDED'::character varying, 'STALE'::character varying])::text[])))
);


--
-- Name: allocation_batches_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.allocation_batches_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: allocation_batches_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.allocation_batches_id_seq OWNED BY public.allocation_batches.id;


--
-- Name: audit_checks; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.audit_checks (
    id bigint NOT NULL,
    checked_at timestamp with time zone DEFAULT clock_timestamp() NOT NULL,
    checked_by bigint,
    row_count bigint NOT NULL,
    last_id bigint,
    last_hash character(64),
    photo_count bigint NOT NULL,
    old_photo_count bigint NOT NULL,
    passed boolean NOT NULL,
    broken_id bigint,
    error_kind character varying(10),
    bad_photos jsonb DEFAULT '[]'::jsonb NOT NULL,
    CONSTRAINT audit_checks_error_kind_check CHECK (((error_kind)::text = ANY ((ARRAY['CONTENT'::character varying, 'LINK'::character varying, 'TAIL'::character varying, 'PHOTO'::character varying])::text[])))
);


--
-- Name: audit_checks_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.audit_checks_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: audit_checks_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.audit_checks_id_seq OWNED BY public.audit_checks.id;


--
-- Name: audit_log; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.audit_log (
    id bigint NOT NULL,
    occurred_at timestamp with time zone DEFAULT clock_timestamp() NOT NULL,
    actor_id bigint,
    actor_roles character varying(200),
    action character varying(40) NOT NULL,
    target_type character varying(20) NOT NULL,
    target_id character varying(50) NOT NULL,
    before_state jsonb,
    after_state jsonb,
    reason text,
    prev_hash character(64) NOT NULL,
    hash character(64) NOT NULL
);


--
-- Name: audit_log_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.audit_log_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: audit_log_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.audit_log_id_seq OWNED BY public.audit_log.id;


--
-- Name: bed_spaces; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.bed_spaces (
    id bigint NOT NULL,
    room_id bigint NOT NULL,
    label character varying(10) NOT NULL,
    status character varying(12) DEFAULT 'ACTIVE'::character varying NOT NULL,
    note text,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by bigint,
    CONSTRAINT bed_spaces_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'MAINTENANCE'::character varying, 'STAFF_ONLY'::character varying])::text[])))
);


--
-- Name: bed_spaces_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.bed_spaces_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: bed_spaces_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.bed_spaces_id_seq OWNED BY public.bed_spaces.id;


--
-- Name: bookings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.bookings (
    id bigint NOT NULL,
    application_id bigint,
    student_id bigint NOT NULL,
    bed_space_id bigint NOT NULL,
    term_id bigint NOT NULL,
    check_in_date date,
    check_out_date date,
    status character varying(20) NOT NULL,
    previous_booking_id bigint,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    note text,
    checkin_report_due_at timestamp with time zone,
    review_due_at timestamp with time zone,
    overstay_reminded_on date,
    CONSTRAINT bookings_status_check CHECK (((status)::text = ANY ((ARRAY['ASSIGNED'::character varying, 'CHECKED_IN'::character varying, 'OVERSTAY'::character varying, 'CHECKOUT_PENDING'::character varying, 'CHECKOUT_REVIEW'::character varying, 'CHECKED_OUT'::character varying, 'TRANSFERRED'::character varying, 'CANCELLED'::character varying, 'NO_SHOW'::character varying])::text[])))
);


--
-- Name: bookings_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.bookings_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: bookings_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.bookings_id_seq OWNED BY public.bookings.id;


--
-- Name: buildings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.buildings (
    id bigint NOT NULL,
    code character varying(30) NOT NULL,
    name character varying(100) NOT NULL,
    note text,
    active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by bigint
);


--
-- Name: buildings_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.buildings_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: buildings_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.buildings_id_seq OWNED BY public.buildings.id;


--
-- Name: capture_tokens; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.capture_tokens (
    id bigint NOT NULL,
    token character(32) NOT NULL,
    student_id bigint NOT NULL,
    booking_id bigint NOT NULL,
    record_kind character varying(10) NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    used_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT capture_tokens_record_kind_check CHECK (((record_kind)::text = ANY ((ARRAY['CHECK_IN'::character varying, 'CHECK_OUT'::character varying])::text[])))
);


--
-- Name: capture_tokens_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.capture_tokens_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: capture_tokens_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.capture_tokens_id_seq OWNED BY public.capture_tokens.id;


--
-- Name: checkout_reviews; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.checkout_reviews (
    booking_id bigint NOT NULL,
    items jsonb NOT NULL,
    photo_paths text[] DEFAULT '{}'::text[] NOT NULL,
    damage_amount numeric(12,0),
    damage_reason text,
    note text,
    statement jsonb NOT NULL,
    final_statement jsonb,
    reviewed_by bigint,
    reviewed_at timestamp with time zone NOT NULL,
    disputed_at timestamp with time zone,
    legacy_damage boolean DEFAULT false NOT NULL,
    overstay_override numeric(12,0),
    overstay_reason text,
    leave_reason character varying(12),
    resent_at timestamp with time zone,
    item_photos jsonb DEFAULT '{}'::jsonb NOT NULL,
    CONSTRAINT checkout_reviews_overstay_override_check CHECK ((overstay_override >= (0)::numeric))
);


--
-- Name: checkout_settlements; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.checkout_settlements (
    id bigint NOT NULL,
    booking_id bigint NOT NULL,
    deposit_id bigint,
    deposit_amount numeric(12,0) NOT NULL,
    damage_amount numeric(12,0) NOT NULL,
    unpaid_utility_amount numeric(12,0) DEFAULT 0 NOT NULL,
    room_refund_amount numeric(12,0) NOT NULL,
    refund_amount numeric(12,0) NOT NULL,
    damage_invoice_id bigint,
    note text,
    created_at timestamp with time zone NOT NULL,
    leave_reason character varying(12)
);


--
-- Name: checkout_settlements_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.checkout_settlements_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: checkout_settlements_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.checkout_settlements_id_seq OWNED BY public.checkout_settlements.id;


--
-- Name: credit_violations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.credit_violations (
    id bigint NOT NULL,
    student_id bigint NOT NULL,
    occurred_on date NOT NULL,
    content character varying(500) NOT NULL,
    points integer NOT NULL,
    recorded_by bigint NOT NULL,
    recorded_at timestamp with time zone NOT NULL,
    cancelled_by bigint,
    cancelled_at timestamp with time zone,
    cancel_reason character varying(500),
    CONSTRAINT credit_violations_check CHECK ((((cancelled_at IS NULL) = (cancelled_by IS NULL)) AND ((cancelled_at IS NULL) = (cancel_reason IS NULL)))),
    CONSTRAINT credit_violations_content_check CHECK (((char_length((content)::text) >= 10) AND (char_length((content)::text) <= 500))),
    CONSTRAINT credit_violations_points_check CHECK (((points >= 1) AND (points <= 100)))
);


--
-- Name: credit_violations_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.credit_violations_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: credit_violations_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.credit_violations_id_seq OWNED BY public.credit_violations.id;


--
-- Name: damage_charge_shares; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.damage_charge_shares (
    id bigint NOT NULL,
    charge_id bigint NOT NULL,
    student_id bigint NOT NULL,
    booking_id bigint NOT NULL,
    amount numeric(12,0) NOT NULL,
    invoice_id bigint,
    CONSTRAINT damage_charge_shares_amount_check CHECK ((amount >= (0)::numeric))
);


--
-- Name: damage_charge_shares_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.damage_charge_shares_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: damage_charge_shares_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.damage_charge_shares_id_seq OWNED BY public.damage_charge_shares.id;


--
-- Name: damage_charges; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.damage_charges (
    id bigint NOT NULL,
    booking_id bigint NOT NULL,
    room_id bigint NOT NULL,
    item_code character varying(50) NOT NULL,
    item_name character varying(200) NOT NULL,
    scope character varying(10) NOT NULL,
    total_amount numeric(12,0) NOT NULL,
    status character varying(10) DEFAULT 'PENDING'::character varying NOT NULL,
    decision_reason text,
    decided_by bigint,
    decided_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT damage_charges_scope_check CHECK (((scope)::text = ANY ((ARRAY['PERSONAL'::character varying, 'SHARED'::character varying])::text[]))),
    CONSTRAINT damage_charges_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'DISPUTED'::character varying, 'DECIDED'::character varying, 'ISSUED'::character varying, 'WAIVED'::character varying])::text[])))
);


--
-- Name: damage_charges_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.damage_charges_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: damage_charges_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.damage_charges_id_seq OWNED BY public.damage_charges.id;


--
-- Name: demo_clock; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.demo_clock (
    id integer NOT NULL,
    offset_seconds bigint DEFAULT 0 NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by bigint,
    CONSTRAINT demo_clock_id_check CHECK ((id = 1))
);


--
-- Name: deposits; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.deposits (
    id bigint NOT NULL,
    student_id bigint NOT NULL,
    invoice_id bigint,
    amount numeric(12,0) NOT NULL,
    status character varying(10) NOT NULL,
    created_at timestamp with time zone NOT NULL,
    settled_at timestamp with time zone,
    CONSTRAINT deposits_status_check CHECK (((status)::text = ANY ((ARRAY['HELD'::character varying, 'SETTLED'::character varying])::text[])))
);


--
-- Name: deposits_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.deposits_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: deposits_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.deposits_id_seq OWNED BY public.deposits.id;


--
-- Name: device_tokens; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.device_tokens (
    token character varying(1000) NOT NULL,
    student_id bigint NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL
);


--
-- Name: flyway_schema_history; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.flyway_schema_history (
    installed_rank integer NOT NULL,
    version character varying(50),
    description character varying(200) NOT NULL,
    type character varying(20) NOT NULL,
    script character varying(1000) NOT NULL,
    checksum integer,
    installed_by character varying(100) NOT NULL,
    installed_on timestamp without time zone DEFAULT now() NOT NULL,
    execution_time integer NOT NULL,
    success boolean NOT NULL
);


--
-- Name: group_code_failures; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.group_code_failures (
    id bigint NOT NULL,
    student_id bigint NOT NULL,
    created_at timestamp with time zone NOT NULL
);


--
-- Name: group_code_failures_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.group_code_failures_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: group_code_failures_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.group_code_failures_id_seq OWNED BY public.group_code_failures.id;


--
-- Name: inspection_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.inspection_items (
    id bigint NOT NULL,
    code character varying(30) NOT NULL,
    name character varying(100) NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    active boolean DEFAULT true NOT NULL,
    damage_price numeric(12,0) DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    scope character varying(10) DEFAULT 'PERSONAL'::character varying NOT NULL,
    category character varying(50) DEFAULT 'Khác'::character varying NOT NULL,
    CONSTRAINT inspection_items_damage_price_check CHECK ((damage_price >= (0)::numeric)),
    CONSTRAINT inspection_items_scope_check CHECK (((scope)::text = ANY ((ARRAY['PERSONAL'::character varying, 'SHARED'::character varying])::text[])))
);


--
-- Name: inspection_items_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.inspection_items_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: inspection_items_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.inspection_items_id_seq OWNED BY public.inspection_items.id;


--
-- Name: inspection_records; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.inspection_records (
    id bigint NOT NULL,
    booking_id bigint NOT NULL,
    kind character varying(10) NOT NULL,
    items jsonb NOT NULL,
    photo_paths text[] DEFAULT '{}'::text[] NOT NULL,
    note text,
    created_by bigint,
    created_at timestamp with time zone NOT NULL,
    submitted_by_role character varying(10) DEFAULT 'STAFF'::character varying NOT NULL,
    auto_accepted boolean DEFAULT false NOT NULL,
    item_photos jsonb DEFAULT '{}'::jsonb NOT NULL,
    CONSTRAINT inspection_records_kind_check CHECK (((kind)::text = ANY ((ARRAY['CHECK_IN'::character varying, 'CHECK_OUT'::character varying])::text[]))),
    CONSTRAINT inspection_records_submitted_by_role_check CHECK (((submitted_by_role)::text = ANY ((ARRAY['STUDENT'::character varying, 'STAFF'::character varying, 'AUTO'::character varying])::text[])))
);


--
-- Name: inspection_records_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.inspection_records_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: inspection_records_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.inspection_records_id_seq OWNED BY public.inspection_records.id;


--
-- Name: invoice_lines; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.invoice_lines (
    id bigint NOT NULL,
    invoice_id bigint NOT NULL,
    line_type character varying(10) NOT NULL,
    description text NOT NULL,
    amount numeric(12,0) NOT NULL,
    CONSTRAINT invoice_lines_amount_check CHECK ((amount >= (0)::numeric)),
    CONSTRAINT invoice_lines_line_type_check CHECK (((line_type)::text = ANY ((ARRAY['ROOM_FEE'::character varying, 'DEPOSIT'::character varying, 'DAMAGE'::character varying, 'ROOM_DIFF'::character varying, 'UTILITY'::character varying, 'OVERSTAY'::character varying])::text[])))
);


--
-- Name: invoice_lines_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.invoice_lines_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: invoice_lines_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.invoice_lines_id_seq OWNED BY public.invoice_lines.id;


--
-- Name: invoices; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.invoices (
    id bigint NOT NULL,
    code character varying(12) GENERATED ALWAYS AS (('CS'::text || lpad((id)::text, 8, '0'::text))) STORED,
    student_id bigint NOT NULL,
    term_id bigint NOT NULL,
    application_id bigint,
    kind character varying(12) NOT NULL,
    amount numeric(12,0) NOT NULL,
    paid_amount numeric(12,0) DEFAULT 0 NOT NULL,
    status character varying(16) NOT NULL,
    due_at timestamp with time zone,
    paid_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    booking_id bigint,
    utility_period_id bigint,
    note text,
    utility_run_id bigint,
    CONSTRAINT invoices_amount_check CHECK ((amount >= (0)::numeric)),
    CONSTRAINT invoices_kind_check CHECK (((kind)::text = ANY ((ARRAY['REGISTRATION'::character varying, 'UTILITY'::character varying, 'DAMAGE'::character varying, 'ROOM_DIFF'::character varying, 'OVERSTAY'::character varying])::text[]))),
    CONSTRAINT invoices_status_check CHECK (((status)::text = ANY ((ARRAY['UNPAID'::character varying, 'PARTIALLY_PAID'::character varying, 'PAID'::character varying, 'CANCELLED'::character varying])::text[])))
);


--
-- Name: invoices_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.invoices_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: invoices_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.invoices_id_seq OWNED BY public.invoices.id;


--
-- Name: job_runs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.job_runs (
    job_name character varying(50) NOT NULL,
    last_run_date date,
    last_run_at timestamp with time zone,
    last_result jsonb
);


--
-- Name: meter_readings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.meter_readings (
    id bigint NOT NULL,
    period_id bigint NOT NULL,
    room_id bigint NOT NULL,
    elec_prev numeric(12,2) NOT NULL,
    elec_curr numeric(12,2) NOT NULL,
    water_prev numeric(12,2) NOT NULL,
    water_curr numeric(12,2) NOT NULL,
    meter_replaced boolean DEFAULT false NOT NULL,
    note text,
    entered_by bigint,
    entered_at timestamp with time zone NOT NULL,
    CONSTRAINT meter_readings_check CHECK (((elec_curr >= elec_prev) AND (water_curr >= water_prev))),
    CONSTRAINT meter_readings_elec_prev_check CHECK ((elec_prev >= (0)::numeric)),
    CONSTRAINT meter_readings_water_prev_check CHECK ((water_prev >= (0)::numeric))
);


--
-- Name: meter_readings_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.meter_readings_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: meter_readings_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.meter_readings_id_seq OWNED BY public.meter_readings.id;


--
-- Name: notifications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.notifications (
    id bigint NOT NULL,
    student_id bigint NOT NULL,
    title character varying(200) NOT NULL,
    body text NOT NULL,
    read_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL
);


--
-- Name: notifications_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.notifications_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: notifications_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.notifications_id_seq OWNED BY public.notifications.id;


--
-- Name: otp_codes; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.otp_codes (
    id bigint NOT NULL,
    user_id bigint NOT NULL,
    code_hash character varying(100) NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    used_at timestamp with time zone,
    attempts integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone NOT NULL
);


--
-- Name: otp_codes_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.otp_codes_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: otp_codes_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.otp_codes_id_seq OWNED BY public.otp_codes.id;


--
-- Name: payment_transactions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payment_transactions (
    id bigint NOT NULL,
    gateway character varying(20) NOT NULL,
    gateway_tx_id character varying(100) NOT NULL,
    amount numeric(12,0) NOT NULL,
    content text NOT NULL,
    received_at timestamp with time zone NOT NULL,
    invoice_id bigint,
    result character varying(10) NOT NULL,
    note text,
    refund_due numeric(12,0) DEFAULT 0 NOT NULL,
    refunded_at timestamp with time zone,
    refund_note text,
    refunded_by bigint,
    matched_by bigint,
    matched_at timestamp with time zone,
    raw jsonb,
    created_at timestamp with time zone NOT NULL,
    refunded_amount numeric(12,0) DEFAULT 0 NOT NULL,
    CONSTRAINT payment_transactions_amount_check CHECK ((amount > (0)::numeric)),
    CONSTRAINT payment_transactions_result_check CHECK (((result)::text = ANY ((ARRAY['MATCHED'::character varying, 'UNDERPAID'::character varying, 'OVERPAID'::character varying, 'LATE'::character varying, 'UNMATCHED'::character varying])::text[])))
);


--
-- Name: payment_transactions_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.payment_transactions_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: payment_transactions_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.payment_transactions_id_seq OWNED BY public.payment_transactions.id;


--
-- Name: refund_accounts; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.refund_accounts (
    student_id bigint NOT NULL,
    bank_bin character(6) NOT NULL,
    account_no character varying(20) NOT NULL,
    holder_name character varying(100) NOT NULL,
    updated_at timestamp with time zone NOT NULL
);


--
-- Name: refunds; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.refunds (
    id bigint NOT NULL,
    student_id bigint NOT NULL,
    booking_id bigint,
    kind character varying(10) NOT NULL,
    amount numeric(12,0) NOT NULL,
    reason text NOT NULL,
    created_at timestamp with time zone NOT NULL,
    refunded_at timestamp with time zone,
    refund_ref character varying(100),
    refund_note text,
    refunded_by bigint,
    exported_at timestamp with time zone,
    bounced_at timestamp with time zone,
    CONSTRAINT refunds_amount_check CHECK ((amount > (0)::numeric)),
    CONSTRAINT refunds_kind_check CHECK (((kind)::text = ANY ((ARRAY['ROOM_FEE'::character varying, 'DEPOSIT'::character varying, 'ROOM_DIFF'::character varying])::text[])))
);


--
-- Name: refunds_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.refunds_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: refunds_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.refunds_id_seq OWNED BY public.refunds.id;


--
-- Name: room_applications; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.room_applications (
    id bigint NOT NULL,
    student_id bigint NOT NULL,
    term_id bigint NOT NULL,
    room_type_id bigint NOT NULL,
    gender character varying(10) NOT NULL,
    type character varying(10) NOT NULL,
    renewal_bed_space_id bigint,
    renewal_from_booking_id bigint,
    group_id bigint,
    group_joined_at timestamp with time zone,
    status character varying(30) NOT NULL,
    hold_expires_at timestamp with time zone NOT NULL,
    paid_at timestamp with time zone,
    cancelled_at timestamp with time zone,
    cancelled_by bigint,
    cancel_reason text,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    note text,
    expired_at timestamp with time zone,
    CONSTRAINT room_applications_check CHECK ((((type)::text = 'RENEWAL'::text) = (renewal_bed_space_id IS NOT NULL))),
    CONSTRAINT room_applications_gender_check CHECK (((gender)::text = ANY ((ARRAY['MALE'::character varying, 'FEMALE'::character varying])::text[]))),
    CONSTRAINT room_applications_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING_PAYMENT'::character varying, 'PAID_WAITING_ALLOCATION'::character varying, 'ALLOCATED'::character varying, 'LATE_PAYMENT_HOLD'::character varying, 'EXPIRED'::character varying, 'CANCELLED'::character varying])::text[]))),
    CONSTRAINT room_applications_type_check CHECK (((type)::text = ANY ((ARRAY['RENEWAL'::character varying, 'NEW'::character varying])::text[])))
);


--
-- Name: room_applications_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.room_applications_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: room_applications_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.room_applications_id_seq OWNED BY public.room_applications.id;


--
-- Name: room_types; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.room_types (
    id bigint NOT NULL,
    code character varying(30) NOT NULL,
    name character varying(100) NOT NULL,
    capacity integer NOT NULL,
    has_air_conditioner boolean DEFAULT false NOT NULL,
    description text,
    elec_quota_kwh_per_bed_month numeric(8,2) DEFAULT 0 NOT NULL,
    water_quota_m3_per_bed_month numeric(8,2) DEFAULT 0 NOT NULL,
    active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by bigint,
    elec_quota_kwh_per_room_term numeric(8,2) DEFAULT 200 NOT NULL,
    water_quota_m3_per_room_term numeric(8,2) DEFAULT 12 NOT NULL,
    CONSTRAINT room_types_capacity_check CHECK (((capacity >= 1) AND (capacity <= 20))),
    CONSTRAINT room_types_elec_quota_kwh_per_bed_month_check CHECK ((elec_quota_kwh_per_bed_month >= (0)::numeric)),
    CONSTRAINT room_types_elec_quota_kwh_per_room_term_check CHECK ((elec_quota_kwh_per_room_term >= (0)::numeric)),
    CONSTRAINT room_types_water_quota_m3_per_bed_month_check CHECK ((water_quota_m3_per_bed_month >= (0)::numeric)),
    CONSTRAINT room_types_water_quota_m3_per_room_term_check CHECK ((water_quota_m3_per_room_term >= (0)::numeric))
);


--
-- Name: room_types_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.room_types_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: room_types_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.room_types_id_seq OWNED BY public.room_types.id;


--
-- Name: roommate_groups; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.roommate_groups (
    id bigint NOT NULL,
    code character varying(6) NOT NULL,
    term_id bigint NOT NULL,
    room_type_id bigint NOT NULL,
    gender character varying(10) NOT NULL,
    leader_student_id bigint NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT roommate_groups_gender_check CHECK (((gender)::text = ANY ((ARRAY['MALE'::character varying, 'FEMALE'::character varying])::text[])))
);


--
-- Name: roommate_groups_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.roommate_groups_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: roommate_groups_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.roommate_groups_id_seq OWNED BY public.roommate_groups.id;


--
-- Name: rooms; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.rooms (
    id bigint NOT NULL,
    building_id bigint NOT NULL,
    room_type_id bigint NOT NULL,
    floor integer NOT NULL,
    room_number character varying(20) NOT NULL,
    gender character varying(10) NOT NULL,
    status character varying(10) DEFAULT 'ACTIVE'::character varying NOT NULL,
    note text,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by bigint,
    door_code_enc text,
    door_code_updated_at timestamp with time zone,
    door_code_updated_by bigint,
    CONSTRAINT rooms_floor_check CHECK (((floor >= 0) AND (floor <= 50))),
    CONSTRAINT rooms_gender_check CHECK (((gender)::text = ANY ((ARRAY['MALE'::character varying, 'FEMALE'::character varying])::text[]))),
    CONSTRAINT rooms_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'INACTIVE'::character varying])::text[])))
);


--
-- Name: rooms_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.rooms_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: rooms_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.rooms_id_seq OWNED BY public.rooms.id;


--
-- Name: settlement_disputes; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.settlement_disputes (
    id bigint NOT NULL,
    review_booking_id bigint NOT NULL,
    booking_id bigint NOT NULL,
    student_id bigint NOT NULL,
    reason text NOT NULL,
    created_at timestamp with time zone NOT NULL,
    decided_at timestamp with time zone
);


--
-- Name: settlement_disputes_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.settlement_disputes_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: settlement_disputes_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.settlement_disputes_id_seq OWNED BY public.settlement_disputes.id;


--
-- Name: staff_tasks; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.staff_tasks (
    id bigint NOT NULL,
    type character varying(20) NOT NULL,
    room_id bigint NOT NULL,
    booking_id bigint,
    due_at timestamp with time zone NOT NULL,
    status character varying(10) DEFAULT 'OPEN'::character varying NOT NULL,
    inspected_at timestamp with time zone,
    door_code_changed_at timestamp with time zone,
    done_at timestamp with time zone,
    done_by bigint,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT staff_tasks_status_check CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'DONE'::character varying])::text[]))),
    CONSTRAINT staff_tasks_type_check CHECK (((type)::text = ANY ((ARRAY['ROOM_CHECK'::character varying, 'DOOR_CODE'::character varying, 'DISPUTE'::character varying, 'OVERSTAY_CONTACT'::character varying])::text[])))
);


--
-- Name: staff_tasks_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.staff_tasks_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: staff_tasks_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.staff_tasks_id_seq OWNED BY public.staff_tasks.id;


--
-- Name: students; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.students (
    id bigint NOT NULL,
    student_code character varying(20) NOT NULL,
    email character varying(255) NOT NULL,
    full_name character varying(100) NOT NULL,
    gender character varying(10) NOT NULL,
    cohort character varying(10) NOT NULL,
    major character varying(10) NOT NULL,
    academic_status character varying(10) DEFAULT 'ACTIVE'::character varying NOT NULL,
    lifestyle jsonb,
    lifestyle_updated_at timestamp with time zone,
    imported_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by bigint,
    debt_reminded_on date,
    CONSTRAINT students_academic_status_check CHECK (((academic_status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'RESERVED'::character varying, 'DROPPED'::character varying])::text[]))),
    CONSTRAINT students_gender_check CHECK (((gender)::text = ANY ((ARRAY['MALE'::character varying, 'FEMALE'::character varying])::text[])))
);


--
-- Name: students_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.students_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: students_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.students_id_seq OWNED BY public.students.id;


--
-- Name: survey_questions; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.survey_questions (
    id bigint NOT NULL,
    code character varying(30) NOT NULL,
    text character varying(255) NOT NULL,
    low_label character varying(100) NOT NULL,
    high_label character varying(100) NOT NULL,
    weight integer DEFAULT 1 NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    active boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by bigint,
    CONSTRAINT survey_questions_weight_check CHECK (((weight >= 1) AND (weight <= 5)))
);


--
-- Name: survey_questions_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.survey_questions_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: survey_questions_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.survey_questions_id_seq OWNED BY public.survey_questions.id;


--
-- Name: system_settings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.system_settings (
    key character varying(50) NOT NULL,
    value text NOT NULL,
    value_type character varying(10) NOT NULL,
    description text,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by bigint
);


--
-- Name: term_room_prices; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.term_room_prices (
    term_id bigint NOT NULL,
    room_type_id bigint NOT NULL,
    price numeric(12,0) NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by bigint,
    CONSTRAINT term_room_prices_price_check CHECK ((price >= (0)::numeric))
);


--
-- Name: uploaded_files; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.uploaded_files (
    id uuid NOT NULL,
    content_type character varying(20) NOT NULL,
    size_bytes bigint NOT NULL,
    uploaded_by bigint,
    created_at timestamp with time zone NOT NULL,
    sha256 character(64),
    captured_at timestamp with time zone,
    capture_token_id bigint
);


--
-- Name: users; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.users (
    id bigint NOT NULL,
    email character varying(255) NOT NULL,
    password_hash character varying(100),
    student_id bigint,
    roles text[] NOT NULL,
    enabled boolean DEFAULT true NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    full_name character varying(100),
    token_version integer DEFAULT 0 NOT NULL,
    password_change_required boolean DEFAULT false NOT NULL,
    temp_password_expires_at timestamp with time zone,
    last_login_at timestamp with time zone
);


--
-- Name: users_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.users_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: users_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.users_id_seq OWNED BY public.users.id;


--
-- Name: utility_periods; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.utility_periods (
    id bigint NOT NULL,
    month date NOT NULL,
    status character varying(10) NOT NULL,
    elec_price numeric(12,0),
    water_price numeric(12,0),
    preview_hash character varying(64),
    previewed_at timestamp with time zone,
    issued_at timestamp with time zone,
    issued_by bigint,
    created_by bigint,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT utility_periods_month_check CHECK ((EXTRACT(day FROM month) = (1)::numeric)),
    CONSTRAINT utility_periods_status_check CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'ISSUED'::character varying])::text[])))
);


--
-- Name: utility_periods_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.utility_periods_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: utility_periods_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.utility_periods_id_seq OWNED BY public.utility_periods.id;


--
-- Name: utility_room_results; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.utility_room_results (
    period_id bigint,
    room_id bigint NOT NULL,
    days integer NOT NULL,
    total_nights bigint NOT NULL,
    elec_used numeric(12,2) NOT NULL,
    water_used numeric(12,2) NOT NULL,
    elec_quota numeric(12,2) NOT NULL,
    water_quota numeric(12,2) NOT NULL,
    elec_excess numeric(12,2) NOT NULL,
    water_excess numeric(12,2) NOT NULL,
    elec_price numeric(12,0) NOT NULL,
    water_price numeric(12,0) NOT NULL,
    elec_amount numeric(12,0) NOT NULL,
    water_amount numeric(12,0) NOT NULL,
    total numeric(12,0) NOT NULL,
    id bigint NOT NULL,
    run_id bigint,
    CONSTRAINT utility_room_results_owner CHECK (((period_id IS NULL) <> (run_id IS NULL)))
);


--
-- Name: utility_room_results_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.utility_room_results_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: utility_room_results_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.utility_room_results_id_seq OWNED BY public.utility_room_results.id;


--
-- Name: utility_runs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.utility_runs (
    id bigint NOT NULL,
    term_id bigint NOT NULL,
    status character varying(10) NOT NULL,
    split_mode character varying(10),
    elec_price numeric(12,0),
    water_price numeric(12,0),
    preview_hash character varying(64),
    previewed_at timestamp with time zone,
    issued_at timestamp with time zone,
    issued_by bigint,
    created_by bigint,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT utility_runs_split_mode_check CHECK (((split_mode)::text = ANY ((ARRAY['NIGHTS'::character varying, 'EQUAL'::character varying])::text[]))),
    CONSTRAINT utility_runs_status_check CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'PREVIEWED'::character varying, 'ISSUED'::character varying])::text[])))
);


--
-- Name: utility_runs_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.utility_runs_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: utility_runs_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.utility_runs_id_seq OWNED BY public.utility_runs.id;


--
-- Name: utility_shares; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.utility_shares (
    id bigint NOT NULL,
    period_id bigint,
    room_id bigint NOT NULL,
    booking_id bigint NOT NULL,
    student_id bigint NOT NULL,
    nights bigint NOT NULL,
    amount numeric(12,0) NOT NULL,
    invoice_id bigint,
    run_id bigint,
    CONSTRAINT utility_shares_amount_check CHECK ((amount >= (0)::numeric)),
    CONSTRAINT utility_shares_owner CHECK (((period_id IS NULL) <> (run_id IS NULL)))
);


--
-- Name: utility_shares_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.utility_shares_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: utility_shares_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.utility_shares_id_seq OWNED BY public.utility_shares.id;


--
-- Name: academic_terms id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.academic_terms ALTER COLUMN id SET DEFAULT nextval('public.academic_terms_id_seq'::regclass);


--
-- Name: allocation_batches id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.allocation_batches ALTER COLUMN id SET DEFAULT nextval('public.allocation_batches_id_seq'::regclass);


--
-- Name: audit_checks id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_checks ALTER COLUMN id SET DEFAULT nextval('public.audit_checks_id_seq'::regclass);


--
-- Name: audit_log id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_log ALTER COLUMN id SET DEFAULT nextval('public.audit_log_id_seq'::regclass);


--
-- Name: bed_spaces id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bed_spaces ALTER COLUMN id SET DEFAULT nextval('public.bed_spaces_id_seq'::regclass);


--
-- Name: bookings id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bookings ALTER COLUMN id SET DEFAULT nextval('public.bookings_id_seq'::regclass);


--
-- Name: buildings id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.buildings ALTER COLUMN id SET DEFAULT nextval('public.buildings_id_seq'::regclass);


--
-- Name: capture_tokens id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.capture_tokens ALTER COLUMN id SET DEFAULT nextval('public.capture_tokens_id_seq'::regclass);


--
-- Name: checkout_settlements id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.checkout_settlements ALTER COLUMN id SET DEFAULT nextval('public.checkout_settlements_id_seq'::regclass);


--
-- Name: credit_violations id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.credit_violations ALTER COLUMN id SET DEFAULT nextval('public.credit_violations_id_seq'::regclass);


--
-- Name: damage_charge_shares id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.damage_charge_shares ALTER COLUMN id SET DEFAULT nextval('public.damage_charge_shares_id_seq'::regclass);


--
-- Name: damage_charges id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.damage_charges ALTER COLUMN id SET DEFAULT nextval('public.damage_charges_id_seq'::regclass);


--
-- Name: deposits id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.deposits ALTER COLUMN id SET DEFAULT nextval('public.deposits_id_seq'::regclass);


--
-- Name: group_code_failures id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.group_code_failures ALTER COLUMN id SET DEFAULT nextval('public.group_code_failures_id_seq'::regclass);


--
-- Name: inspection_items id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inspection_items ALTER COLUMN id SET DEFAULT nextval('public.inspection_items_id_seq'::regclass);


--
-- Name: inspection_records id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inspection_records ALTER COLUMN id SET DEFAULT nextval('public.inspection_records_id_seq'::regclass);


--
-- Name: invoice_lines id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_lines ALTER COLUMN id SET DEFAULT nextval('public.invoice_lines_id_seq'::regclass);


--
-- Name: invoices id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoices ALTER COLUMN id SET DEFAULT nextval('public.invoices_id_seq'::regclass);


--
-- Name: meter_readings id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meter_readings ALTER COLUMN id SET DEFAULT nextval('public.meter_readings_id_seq'::regclass);


--
-- Name: notifications id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications ALTER COLUMN id SET DEFAULT nextval('public.notifications_id_seq'::regclass);


--
-- Name: otp_codes id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.otp_codes ALTER COLUMN id SET DEFAULT nextval('public.otp_codes_id_seq'::regclass);


--
-- Name: payment_transactions id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_transactions ALTER COLUMN id SET DEFAULT nextval('public.payment_transactions_id_seq'::regclass);


--
-- Name: refunds id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.refunds ALTER COLUMN id SET DEFAULT nextval('public.refunds_id_seq'::regclass);


--
-- Name: room_applications id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_applications ALTER COLUMN id SET DEFAULT nextval('public.room_applications_id_seq'::regclass);


--
-- Name: room_types id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_types ALTER COLUMN id SET DEFAULT nextval('public.room_types_id_seq'::regclass);


--
-- Name: roommate_groups id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.roommate_groups ALTER COLUMN id SET DEFAULT nextval('public.roommate_groups_id_seq'::regclass);


--
-- Name: rooms id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rooms ALTER COLUMN id SET DEFAULT nextval('public.rooms_id_seq'::regclass);


--
-- Name: settlement_disputes id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_disputes ALTER COLUMN id SET DEFAULT nextval('public.settlement_disputes_id_seq'::regclass);


--
-- Name: staff_tasks id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_tasks ALTER COLUMN id SET DEFAULT nextval('public.staff_tasks_id_seq'::regclass);


--
-- Name: students id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.students ALTER COLUMN id SET DEFAULT nextval('public.students_id_seq'::regclass);


--
-- Name: survey_questions id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.survey_questions ALTER COLUMN id SET DEFAULT nextval('public.survey_questions_id_seq'::regclass);


--
-- Name: users id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users ALTER COLUMN id SET DEFAULT nextval('public.users_id_seq'::regclass);


--
-- Name: utility_periods id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_periods ALTER COLUMN id SET DEFAULT nextval('public.utility_periods_id_seq'::regclass);


--
-- Name: utility_room_results id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_room_results ALTER COLUMN id SET DEFAULT nextval('public.utility_room_results_id_seq'::regclass);


--
-- Name: utility_runs id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_runs ALTER COLUMN id SET DEFAULT nextval('public.utility_runs_id_seq'::regclass);


--
-- Name: utility_shares id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_shares ALTER COLUMN id SET DEFAULT nextval('public.utility_shares_id_seq'::regclass);


--
-- Name: academic_terms academic_terms_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.academic_terms
    ADD CONSTRAINT academic_terms_code_key UNIQUE (code);


--
-- Name: academic_terms academic_terms_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.academic_terms
    ADD CONSTRAINT academic_terms_pkey PRIMARY KEY (id);


--
-- Name: academic_terms academic_terms_season_year_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.academic_terms
    ADD CONSTRAINT academic_terms_season_year_key UNIQUE (season, year);


--
-- Name: ai_explanations ai_explanations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.ai_explanations
    ADD CONSTRAINT ai_explanations_pkey PRIMARY KEY (hash);


--
-- Name: allocation_batches allocation_batches_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.allocation_batches
    ADD CONSTRAINT allocation_batches_pkey PRIMARY KEY (id);


--
-- Name: audit_checks audit_checks_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_checks
    ADD CONSTRAINT audit_checks_pkey PRIMARY KEY (id);


--
-- Name: audit_log audit_log_hash_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_log
    ADD CONSTRAINT audit_log_hash_key UNIQUE (hash);


--
-- Name: audit_log audit_log_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_log
    ADD CONSTRAINT audit_log_pkey PRIMARY KEY (id);


--
-- Name: bed_spaces bed_spaces_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bed_spaces
    ADD CONSTRAINT bed_spaces_pkey PRIMARY KEY (id);


--
-- Name: bed_spaces bed_spaces_room_id_label_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bed_spaces
    ADD CONSTRAINT bed_spaces_room_id_label_key UNIQUE (room_id, label);


--
-- Name: bookings bookings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bookings
    ADD CONSTRAINT bookings_pkey PRIMARY KEY (id);


--
-- Name: buildings buildings_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.buildings
    ADD CONSTRAINT buildings_code_key UNIQUE (code);


--
-- Name: buildings buildings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.buildings
    ADD CONSTRAINT buildings_pkey PRIMARY KEY (id);


--
-- Name: capture_tokens capture_tokens_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.capture_tokens
    ADD CONSTRAINT capture_tokens_pkey PRIMARY KEY (id);


--
-- Name: capture_tokens capture_tokens_token_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.capture_tokens
    ADD CONSTRAINT capture_tokens_token_key UNIQUE (token);


--
-- Name: checkout_reviews checkout_reviews_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.checkout_reviews
    ADD CONSTRAINT checkout_reviews_pkey PRIMARY KEY (booking_id);


--
-- Name: checkout_settlements checkout_settlements_booking_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.checkout_settlements
    ADD CONSTRAINT checkout_settlements_booking_id_key UNIQUE (booking_id);


--
-- Name: checkout_settlements checkout_settlements_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.checkout_settlements
    ADD CONSTRAINT checkout_settlements_pkey PRIMARY KEY (id);


--
-- Name: credit_violations credit_violations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.credit_violations
    ADD CONSTRAINT credit_violations_pkey PRIMARY KEY (id);


--
-- Name: damage_charge_shares damage_charge_shares_charge_id_booking_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.damage_charge_shares
    ADD CONSTRAINT damage_charge_shares_charge_id_booking_id_key UNIQUE (charge_id, booking_id);


--
-- Name: damage_charge_shares damage_charge_shares_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.damage_charge_shares
    ADD CONSTRAINT damage_charge_shares_pkey PRIMARY KEY (id);


--
-- Name: damage_charges damage_charges_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.damage_charges
    ADD CONSTRAINT damage_charges_pkey PRIMARY KEY (id);


--
-- Name: demo_clock demo_clock_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.demo_clock
    ADD CONSTRAINT demo_clock_pkey PRIMARY KEY (id);


--
-- Name: deposits deposits_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.deposits
    ADD CONSTRAINT deposits_pkey PRIMARY KEY (id);


--
-- Name: device_tokens device_tokens_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.device_tokens
    ADD CONSTRAINT device_tokens_pkey PRIMARY KEY (token);


--
-- Name: flyway_schema_history flyway_schema_history_pk; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.flyway_schema_history
    ADD CONSTRAINT flyway_schema_history_pk PRIMARY KEY (installed_rank);


--
-- Name: group_code_failures group_code_failures_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.group_code_failures
    ADD CONSTRAINT group_code_failures_pkey PRIMARY KEY (id);


--
-- Name: inspection_items inspection_items_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inspection_items
    ADD CONSTRAINT inspection_items_code_key UNIQUE (code);


--
-- Name: inspection_items inspection_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inspection_items
    ADD CONSTRAINT inspection_items_pkey PRIMARY KEY (id);


--
-- Name: inspection_records inspection_records_booking_id_kind_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inspection_records
    ADD CONSTRAINT inspection_records_booking_id_kind_key UNIQUE (booking_id, kind);


--
-- Name: inspection_records inspection_records_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inspection_records
    ADD CONSTRAINT inspection_records_pkey PRIMARY KEY (id);


--
-- Name: invoice_lines invoice_lines_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_lines
    ADD CONSTRAINT invoice_lines_pkey PRIMARY KEY (id);


--
-- Name: invoices invoices_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoices
    ADD CONSTRAINT invoices_code_key UNIQUE (code);


--
-- Name: invoices invoices_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoices
    ADD CONSTRAINT invoices_pkey PRIMARY KEY (id);


--
-- Name: job_runs job_runs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.job_runs
    ADD CONSTRAINT job_runs_pkey PRIMARY KEY (job_name);


--
-- Name: meter_readings meter_readings_period_id_room_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meter_readings
    ADD CONSTRAINT meter_readings_period_id_room_id_key UNIQUE (period_id, room_id);


--
-- Name: meter_readings meter_readings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meter_readings
    ADD CONSTRAINT meter_readings_pkey PRIMARY KEY (id);


--
-- Name: notifications notifications_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT notifications_pkey PRIMARY KEY (id);


--
-- Name: otp_codes otp_codes_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.otp_codes
    ADD CONSTRAINT otp_codes_pkey PRIMARY KEY (id);


--
-- Name: payment_transactions payment_transactions_gateway_gateway_tx_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_transactions
    ADD CONSTRAINT payment_transactions_gateway_gateway_tx_id_key UNIQUE (gateway, gateway_tx_id);


--
-- Name: payment_transactions payment_transactions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_transactions
    ADD CONSTRAINT payment_transactions_pkey PRIMARY KEY (id);


--
-- Name: refund_accounts refund_accounts_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.refund_accounts
    ADD CONSTRAINT refund_accounts_pkey PRIMARY KEY (student_id);


--
-- Name: refunds refunds_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.refunds
    ADD CONSTRAINT refunds_pkey PRIMARY KEY (id);


--
-- Name: room_applications room_applications_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_applications
    ADD CONSTRAINT room_applications_pkey PRIMARY KEY (id);


--
-- Name: room_types room_types_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_types
    ADD CONSTRAINT room_types_code_key UNIQUE (code);


--
-- Name: room_types room_types_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_types
    ADD CONSTRAINT room_types_pkey PRIMARY KEY (id);


--
-- Name: roommate_groups roommate_groups_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.roommate_groups
    ADD CONSTRAINT roommate_groups_code_key UNIQUE (code);


--
-- Name: roommate_groups roommate_groups_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.roommate_groups
    ADD CONSTRAINT roommate_groups_pkey PRIMARY KEY (id);


--
-- Name: rooms rooms_building_id_room_number_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rooms
    ADD CONSTRAINT rooms_building_id_room_number_key UNIQUE (building_id, room_number);


--
-- Name: rooms rooms_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rooms
    ADD CONSTRAINT rooms_pkey PRIMARY KEY (id);


--
-- Name: settlement_disputes settlement_disputes_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_disputes
    ADD CONSTRAINT settlement_disputes_pkey PRIMARY KEY (id);


--
-- Name: settlement_disputes settlement_disputes_review_booking_id_booking_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_disputes
    ADD CONSTRAINT settlement_disputes_review_booking_id_booking_id_key UNIQUE (review_booking_id, booking_id);


--
-- Name: staff_tasks staff_tasks_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_tasks
    ADD CONSTRAINT staff_tasks_pkey PRIMARY KEY (id);


--
-- Name: students students_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.students
    ADD CONSTRAINT students_pkey PRIMARY KEY (id);


--
-- Name: students students_student_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.students
    ADD CONSTRAINT students_student_code_key UNIQUE (student_code);


--
-- Name: survey_questions survey_questions_code_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.survey_questions
    ADD CONSTRAINT survey_questions_code_key UNIQUE (code);


--
-- Name: survey_questions survey_questions_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.survey_questions
    ADD CONSTRAINT survey_questions_pkey PRIMARY KEY (id);


--
-- Name: system_settings system_settings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.system_settings
    ADD CONSTRAINT system_settings_pkey PRIMARY KEY (key);


--
-- Name: term_room_prices term_room_prices_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_room_prices
    ADD CONSTRAINT term_room_prices_pkey PRIMARY KEY (term_id, room_type_id);


--
-- Name: uploaded_files uploaded_files_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.uploaded_files
    ADD CONSTRAINT uploaded_files_pkey PRIMARY KEY (id);


--
-- Name: users users_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_pkey PRIMARY KEY (id);


--
-- Name: users users_student_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT users_student_id_key UNIQUE (student_id);


--
-- Name: utility_periods utility_periods_month_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_periods
    ADD CONSTRAINT utility_periods_month_key UNIQUE (month);


--
-- Name: utility_periods utility_periods_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_periods
    ADD CONSTRAINT utility_periods_pkey PRIMARY KEY (id);


--
-- Name: utility_room_results utility_room_results_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_room_results
    ADD CONSTRAINT utility_room_results_pkey PRIMARY KEY (id);


--
-- Name: utility_runs utility_runs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_runs
    ADD CONSTRAINT utility_runs_pkey PRIMARY KEY (id);


--
-- Name: utility_runs utility_runs_term_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_runs
    ADD CONSTRAINT utility_runs_term_id_key UNIQUE (term_id);


--
-- Name: utility_shares utility_shares_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_shares
    ADD CONSTRAINT utility_shares_pkey PRIMARY KEY (id);


--
-- Name: flyway_schema_history_s_idx; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX flyway_schema_history_s_idx ON public.flyway_schema_history USING btree (success);


--
-- Name: idx_credit_violations_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX idx_credit_violations_student ON public.credit_violations USING btree (student_id);


--
-- Name: ix_allocation_batches_term; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_allocation_batches_term ON public.allocation_batches USING btree (term_id, status);


--
-- Name: ix_applications_group; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_applications_group ON public.room_applications USING btree (group_id);


--
-- Name: ix_applications_quota; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_applications_quota ON public.room_applications USING btree (term_id, room_type_id, gender, status);


--
-- Name: ix_applications_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_applications_student ON public.room_applications USING btree (student_id);


--
-- Name: ix_audit_log_target; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_audit_log_target ON public.audit_log USING btree (target_type, target_id);


--
-- Name: ix_bookings_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_bookings_student ON public.bookings USING btree (student_id);


--
-- Name: ix_bookings_term_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_bookings_term_student ON public.bookings USING btree (term_id, student_id);


--
-- Name: ix_damage_charges_booking; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_damage_charges_booking ON public.damage_charges USING btree (booking_id);


--
-- Name: ix_damage_charges_room_item; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_damage_charges_room_item ON public.damage_charges USING btree (room_id, item_code);


--
-- Name: ix_device_tokens_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_device_tokens_student ON public.device_tokens USING btree (student_id);


--
-- Name: ix_group_code_failures_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_group_code_failures_student ON public.group_code_failures USING btree (student_id, created_at);


--
-- Name: ix_invoice_lines_invoice; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_invoice_lines_invoice ON public.invoice_lines USING btree (invoice_id);


--
-- Name: ix_invoices_open; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_invoices_open ON public.invoices USING btree (student_id) WHERE ((status)::text = ANY ((ARRAY['UNPAID'::character varying, 'PARTIALLY_PAID'::character varying])::text[]));


--
-- Name: ix_invoices_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_invoices_student ON public.invoices USING btree (student_id);


--
-- Name: ix_invoices_term_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_invoices_term_status ON public.invoices USING btree (term_id, status);


--
-- Name: ix_meter_readings_room; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_meter_readings_room ON public.meter_readings USING btree (room_id);


--
-- Name: ix_notifications_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_notifications_student ON public.notifications USING btree (student_id, created_at DESC);


--
-- Name: ix_otp_codes_user_created; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_otp_codes_user_created ON public.otp_codes USING btree (user_id, created_at);


--
-- Name: ix_payment_transactions_invoice; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_payment_transactions_invoice ON public.payment_transactions USING btree (invoice_id);


--
-- Name: ix_payment_transactions_received; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_payment_transactions_received ON public.payment_transactions USING btree (received_at) WHERE (invoice_id IS NOT NULL);


--
-- Name: ix_payment_transactions_refund; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_payment_transactions_refund ON public.payment_transactions USING btree (id) WHERE (refund_due > refunded_amount);


--
-- Name: ix_refunds_pending; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_refunds_pending ON public.refunds USING btree (created_at) WHERE (refunded_at IS NULL);


--
-- Name: ix_refunds_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_refunds_student ON public.refunds USING btree (student_id);


--
-- Name: ix_rooms_room_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_rooms_room_type ON public.rooms USING btree (room_type_id);


--
-- Name: ix_staff_tasks_status_due; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_staff_tasks_status_due ON public.staff_tasks USING btree (status, due_at);


--
-- Name: ix_students_cohort_major; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_students_cohort_major ON public.students USING btree (cohort, major);


--
-- Name: ix_term_room_prices_room_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_term_room_prices_room_type ON public.term_room_prices USING btree (room_type_id);


--
-- Name: ix_utility_shares_invoice; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_utility_shares_invoice ON public.utility_shares USING btree (invoice_id);


--
-- Name: ix_utility_shares_period_room; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_utility_shares_period_room ON public.utility_shares USING btree (period_id, room_id);


--
-- Name: ix_utility_shares_run_room; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_utility_shares_run_room ON public.utility_shares USING btree (run_id, room_id);


--
-- Name: uq_users_email; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX uq_users_email ON public.users USING btree (lower((email)::text));


--
-- Name: ux_applications_renewal_bed; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_applications_renewal_bed ON public.room_applications USING btree (renewal_bed_space_id, term_id) WHERE ((status)::text = ANY ((ARRAY['PENDING_PAYMENT'::character varying, 'PAID_WAITING_ALLOCATION'::character varying, 'ALLOCATED'::character varying])::text[]));


--
-- Name: ux_applications_student_term; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_applications_student_term ON public.room_applications USING btree (student_id, term_id) WHERE ((status)::text = ANY ((ARRAY['PENDING_PAYMENT'::character varying, 'PAID_WAITING_ALLOCATION'::character varying, 'ALLOCATED'::character varying])::text[]));


--
-- Name: ux_bookings_bed_term; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_bookings_bed_term ON public.bookings USING btree (bed_space_id, term_id) WHERE ((status)::text = ANY ((ARRAY['ASSIGNED'::character varying, 'CHECKED_IN'::character varying, 'OVERSTAY'::character varying, 'CHECKOUT_PENDING'::character varying, 'CHECKOUT_REVIEW'::character varying])::text[]));


--
-- Name: ux_deposits_held; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_deposits_held ON public.deposits USING btree (student_id) WHERE ((status)::text = 'HELD'::text);


--
-- Name: ux_invoices_application; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_invoices_application ON public.invoices USING btree (application_id) WHERE ((kind)::text = 'REGISTRATION'::text);


--
-- Name: ux_invoices_utility; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_invoices_utility ON public.invoices USING btree (student_id, utility_period_id) WHERE ((kind)::text = 'UTILITY'::text);


--
-- Name: ux_invoices_utility_run; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_invoices_utility_run ON public.invoices USING btree (student_id, utility_run_id) WHERE (((kind)::text = 'UTILITY'::text) AND (utility_run_id IS NOT NULL));


--
-- Name: ux_rooms_building_number_ci; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_rooms_building_number_ci ON public.rooms USING btree (building_id, lower((room_number)::text));


--
-- Name: ux_staff_tasks_dispute_open; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_staff_tasks_dispute_open ON public.staff_tasks USING btree (booking_id) WHERE (((type)::text = 'DISPUTE'::text) AND ((status)::text = 'OPEN'::text));


--
-- Name: ux_staff_tasks_door_code_open; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_staff_tasks_door_code_open ON public.staff_tasks USING btree (room_id) WHERE (((type)::text = 'DOOR_CODE'::text) AND ((status)::text = 'OPEN'::text));


--
-- Name: ux_staff_tasks_overstay_open; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_staff_tasks_overstay_open ON public.staff_tasks USING btree (booking_id) WHERE (((type)::text = 'OVERSTAY_CONTACT'::text) AND ((status)::text = 'OPEN'::text));


--
-- Name: ux_utility_room_results_period; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_utility_room_results_period ON public.utility_room_results USING btree (period_id, room_id) WHERE (period_id IS NOT NULL);


--
-- Name: ux_utility_room_results_run; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_utility_room_results_run ON public.utility_room_results USING btree (run_id, room_id) WHERE (run_id IS NOT NULL);


--
-- Name: audit_log audit_log_no_change; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER audit_log_no_change BEFORE DELETE OR UPDATE ON public.audit_log FOR EACH ROW EXECUTE FUNCTION public.audit_log_append_only();


--
-- Name: audit_log audit_log_no_truncate; Type: TRIGGER; Schema: public; Owner: -
--

CREATE TRIGGER audit_log_no_truncate BEFORE TRUNCATE ON public.audit_log FOR EACH STATEMENT EXECUTE FUNCTION public.audit_log_append_only();


--
-- Name: allocation_batches allocation_batches_committed_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.allocation_batches
    ADD CONSTRAINT allocation_batches_committed_by_fkey FOREIGN KEY (committed_by) REFERENCES public.users(id);


--
-- Name: allocation_batches allocation_batches_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.allocation_batches
    ADD CONSTRAINT allocation_batches_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id);


--
-- Name: allocation_batches allocation_batches_room_type_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.allocation_batches
    ADD CONSTRAINT allocation_batches_room_type_id_fkey FOREIGN KEY (room_type_id) REFERENCES public.room_types(id);


--
-- Name: allocation_batches allocation_batches_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.allocation_batches
    ADD CONSTRAINT allocation_batches_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.academic_terms(id);


--
-- Name: bed_spaces bed_spaces_room_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bed_spaces
    ADD CONSTRAINT bed_spaces_room_id_fkey FOREIGN KEY (room_id) REFERENCES public.rooms(id) ON DELETE CASCADE;


--
-- Name: bookings bookings_bed_space_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bookings
    ADD CONSTRAINT bookings_bed_space_id_fkey FOREIGN KEY (bed_space_id) REFERENCES public.bed_spaces(id);


--
-- Name: bookings bookings_previous_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bookings
    ADD CONSTRAINT bookings_previous_booking_id_fkey FOREIGN KEY (previous_booking_id) REFERENCES public.bookings(id);


--
-- Name: bookings bookings_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bookings
    ADD CONSTRAINT bookings_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: bookings bookings_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bookings
    ADD CONSTRAINT bookings_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.academic_terms(id);


--
-- Name: capture_tokens capture_tokens_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.capture_tokens
    ADD CONSTRAINT capture_tokens_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: capture_tokens capture_tokens_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.capture_tokens
    ADD CONSTRAINT capture_tokens_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: checkout_reviews checkout_reviews_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.checkout_reviews
    ADD CONSTRAINT checkout_reviews_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: checkout_settlements checkout_settlements_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.checkout_settlements
    ADD CONSTRAINT checkout_settlements_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: checkout_settlements checkout_settlements_damage_invoice_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.checkout_settlements
    ADD CONSTRAINT checkout_settlements_damage_invoice_id_fkey FOREIGN KEY (damage_invoice_id) REFERENCES public.invoices(id);


--
-- Name: checkout_settlements checkout_settlements_deposit_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.checkout_settlements
    ADD CONSTRAINT checkout_settlements_deposit_id_fkey FOREIGN KEY (deposit_id) REFERENCES public.deposits(id);


--
-- Name: credit_violations credit_violations_cancelled_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.credit_violations
    ADD CONSTRAINT credit_violations_cancelled_by_fkey FOREIGN KEY (cancelled_by) REFERENCES public.users(id);


--
-- Name: credit_violations credit_violations_recorded_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.credit_violations
    ADD CONSTRAINT credit_violations_recorded_by_fkey FOREIGN KEY (recorded_by) REFERENCES public.users(id);


--
-- Name: credit_violations credit_violations_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.credit_violations
    ADD CONSTRAINT credit_violations_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id) ON DELETE CASCADE;


--
-- Name: damage_charge_shares damage_charge_shares_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.damage_charge_shares
    ADD CONSTRAINT damage_charge_shares_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: damage_charge_shares damage_charge_shares_charge_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.damage_charge_shares
    ADD CONSTRAINT damage_charge_shares_charge_id_fkey FOREIGN KEY (charge_id) REFERENCES public.damage_charges(id);


--
-- Name: damage_charge_shares damage_charge_shares_invoice_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.damage_charge_shares
    ADD CONSTRAINT damage_charge_shares_invoice_id_fkey FOREIGN KEY (invoice_id) REFERENCES public.invoices(id);


--
-- Name: damage_charge_shares damage_charge_shares_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.damage_charge_shares
    ADD CONSTRAINT damage_charge_shares_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: damage_charges damage_charges_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.damage_charges
    ADD CONSTRAINT damage_charges_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: damage_charges damage_charges_room_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.damage_charges
    ADD CONSTRAINT damage_charges_room_id_fkey FOREIGN KEY (room_id) REFERENCES public.rooms(id);


--
-- Name: deposits deposits_invoice_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.deposits
    ADD CONSTRAINT deposits_invoice_id_fkey FOREIGN KEY (invoice_id) REFERENCES public.invoices(id);


--
-- Name: deposits deposits_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.deposits
    ADD CONSTRAINT deposits_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: device_tokens device_tokens_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.device_tokens
    ADD CONSTRAINT device_tokens_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id) ON DELETE CASCADE;


--
-- Name: bookings fk_bookings_application; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bookings
    ADD CONSTRAINT fk_bookings_application FOREIGN KEY (application_id) REFERENCES public.room_applications(id);


--
-- Name: users fk_users_student; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.users
    ADD CONSTRAINT fk_users_student FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: inspection_records inspection_records_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.inspection_records
    ADD CONSTRAINT inspection_records_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: invoice_lines invoice_lines_invoice_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoice_lines
    ADD CONSTRAINT invoice_lines_invoice_id_fkey FOREIGN KEY (invoice_id) REFERENCES public.invoices(id);


--
-- Name: invoices invoices_application_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoices
    ADD CONSTRAINT invoices_application_id_fkey FOREIGN KEY (application_id) REFERENCES public.room_applications(id);


--
-- Name: invoices invoices_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoices
    ADD CONSTRAINT invoices_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: invoices invoices_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoices
    ADD CONSTRAINT invoices_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: invoices invoices_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoices
    ADD CONSTRAINT invoices_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.academic_terms(id);


--
-- Name: invoices invoices_utility_period_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoices
    ADD CONSTRAINT invoices_utility_period_id_fkey FOREIGN KEY (utility_period_id) REFERENCES public.utility_periods(id);


--
-- Name: invoices invoices_utility_run_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.invoices
    ADD CONSTRAINT invoices_utility_run_id_fkey FOREIGN KEY (utility_run_id) REFERENCES public.utility_runs(id);


--
-- Name: meter_readings meter_readings_period_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meter_readings
    ADD CONSTRAINT meter_readings_period_id_fkey FOREIGN KEY (period_id) REFERENCES public.utility_periods(id);


--
-- Name: meter_readings meter_readings_room_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.meter_readings
    ADD CONSTRAINT meter_readings_room_id_fkey FOREIGN KEY (room_id) REFERENCES public.rooms(id);


--
-- Name: notifications notifications_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.notifications
    ADD CONSTRAINT notifications_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: otp_codes otp_codes_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.otp_codes
    ADD CONSTRAINT otp_codes_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id) ON DELETE CASCADE;


--
-- Name: payment_transactions payment_transactions_invoice_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_transactions
    ADD CONSTRAINT payment_transactions_invoice_id_fkey FOREIGN KEY (invoice_id) REFERENCES public.invoices(id);


--
-- Name: refund_accounts refund_accounts_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.refund_accounts
    ADD CONSTRAINT refund_accounts_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: refunds refunds_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.refunds
    ADD CONSTRAINT refunds_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: refunds refunds_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.refunds
    ADD CONSTRAINT refunds_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: room_applications room_applications_group_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_applications
    ADD CONSTRAINT room_applications_group_id_fkey FOREIGN KEY (group_id) REFERENCES public.roommate_groups(id);


--
-- Name: room_applications room_applications_renewal_bed_space_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_applications
    ADD CONSTRAINT room_applications_renewal_bed_space_id_fkey FOREIGN KEY (renewal_bed_space_id) REFERENCES public.bed_spaces(id);


--
-- Name: room_applications room_applications_renewal_from_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_applications
    ADD CONSTRAINT room_applications_renewal_from_booking_id_fkey FOREIGN KEY (renewal_from_booking_id) REFERENCES public.bookings(id);


--
-- Name: room_applications room_applications_room_type_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_applications
    ADD CONSTRAINT room_applications_room_type_id_fkey FOREIGN KEY (room_type_id) REFERENCES public.room_types(id);


--
-- Name: room_applications room_applications_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_applications
    ADD CONSTRAINT room_applications_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: room_applications room_applications_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_applications
    ADD CONSTRAINT room_applications_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.academic_terms(id);


--
-- Name: roommate_groups roommate_groups_leader_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.roommate_groups
    ADD CONSTRAINT roommate_groups_leader_student_id_fkey FOREIGN KEY (leader_student_id) REFERENCES public.students(id);


--
-- Name: roommate_groups roommate_groups_room_type_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.roommate_groups
    ADD CONSTRAINT roommate_groups_room_type_id_fkey FOREIGN KEY (room_type_id) REFERENCES public.room_types(id);


--
-- Name: roommate_groups roommate_groups_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.roommate_groups
    ADD CONSTRAINT roommate_groups_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.academic_terms(id);


--
-- Name: rooms rooms_building_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rooms
    ADD CONSTRAINT rooms_building_id_fkey FOREIGN KEY (building_id) REFERENCES public.buildings(id);


--
-- Name: rooms rooms_room_type_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.rooms
    ADD CONSTRAINT rooms_room_type_id_fkey FOREIGN KEY (room_type_id) REFERENCES public.room_types(id);


--
-- Name: settlement_disputes settlement_disputes_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_disputes
    ADD CONSTRAINT settlement_disputes_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: settlement_disputes settlement_disputes_review_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_disputes
    ADD CONSTRAINT settlement_disputes_review_booking_id_fkey FOREIGN KEY (review_booking_id) REFERENCES public.bookings(id);


--
-- Name: settlement_disputes settlement_disputes_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.settlement_disputes
    ADD CONSTRAINT settlement_disputes_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: staff_tasks staff_tasks_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_tasks
    ADD CONSTRAINT staff_tasks_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: staff_tasks staff_tasks_room_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_tasks
    ADD CONSTRAINT staff_tasks_room_id_fkey FOREIGN KEY (room_id) REFERENCES public.rooms(id);


--
-- Name: term_room_prices term_room_prices_room_type_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_room_prices
    ADD CONSTRAINT term_room_prices_room_type_id_fkey FOREIGN KEY (room_type_id) REFERENCES public.room_types(id);


--
-- Name: term_room_prices term_room_prices_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_room_prices
    ADD CONSTRAINT term_room_prices_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.academic_terms(id) ON DELETE CASCADE;


--
-- Name: uploaded_files uploaded_files_capture_token_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.uploaded_files
    ADD CONSTRAINT uploaded_files_capture_token_id_fkey FOREIGN KEY (capture_token_id) REFERENCES public.capture_tokens(id);


--
-- Name: utility_room_results utility_room_results_period_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_room_results
    ADD CONSTRAINT utility_room_results_period_id_fkey FOREIGN KEY (period_id) REFERENCES public.utility_periods(id);


--
-- Name: utility_room_results utility_room_results_room_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_room_results
    ADD CONSTRAINT utility_room_results_room_id_fkey FOREIGN KEY (room_id) REFERENCES public.rooms(id);


--
-- Name: utility_room_results utility_room_results_run_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_room_results
    ADD CONSTRAINT utility_room_results_run_id_fkey FOREIGN KEY (run_id) REFERENCES public.utility_runs(id);


--
-- Name: utility_runs utility_runs_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_runs
    ADD CONSTRAINT utility_runs_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.academic_terms(id);


--
-- Name: utility_shares utility_shares_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_shares
    ADD CONSTRAINT utility_shares_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: utility_shares utility_shares_invoice_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_shares
    ADD CONSTRAINT utility_shares_invoice_id_fkey FOREIGN KEY (invoice_id) REFERENCES public.invoices(id);


--
-- Name: utility_shares utility_shares_period_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_shares
    ADD CONSTRAINT utility_shares_period_id_fkey FOREIGN KEY (period_id) REFERENCES public.utility_periods(id);


--
-- Name: utility_shares utility_shares_room_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_shares
    ADD CONSTRAINT utility_shares_room_id_fkey FOREIGN KEY (room_id) REFERENCES public.rooms(id);


--
-- Name: utility_shares utility_shares_run_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_shares
    ADD CONSTRAINT utility_shares_run_id_fkey FOREIGN KEY (run_id) REFERENCES public.utility_runs(id);


--
-- Name: utility_shares utility_shares_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.utility_shares
    ADD CONSTRAINT utility_shares_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- PostgreSQL database dump complete
--

\unrestrict x5BOv0qsNEEO7Y30VVNPC48YEh4x7A8S0aHk9mWLYVbzcLylQxn9KAPSRg0DHwT


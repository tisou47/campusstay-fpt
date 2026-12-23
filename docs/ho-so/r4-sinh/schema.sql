--
-- PostgreSQL database dump
--

\restrict iA5N9ueRhwNejNZn4qgNvaOiDMfSxvPL6KDldCekjfaKYQppZXqnL9bJyP4PeDa

-- Dumped from database version 16.16 (Debian 16.16-1.pgdg13+1)
-- Dumped by pg_dump version 16.16 (Debian 16.16-1.pgdg13+1)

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
    round2_open_at timestamp with time zone,
    round2_close_at timestamp with time zone,
    round2_move_in_on date,
    CONSTRAINT academic_terms_season_check CHECK (((season)::text = ANY ((ARRAY['SPRING'::character varying, 'SUMMER'::character varying, 'FALL'::character varying])::text[]))),
    CONSTRAINT academic_terms_status_check CHECK (((status)::text = ANY ((ARRAY['DRAFT'::character varying, 'OPEN'::character varying, 'ACTIVE'::character varying, 'CLOSED'::character varying])::text[]))),
    CONSTRAINT academic_terms_year_check CHECK (((year >= 2020) AND (year <= 2100))),
    CONSTRAINT ck_academic_terms_round2 CHECK ((num_nonnulls(round2_open_at, round2_close_at, round2_move_in_on) = ANY (ARRAY[0, 3])))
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
-- Name: announcement_buildings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.announcement_buildings (
    announcement_id bigint NOT NULL,
    building_id bigint NOT NULL
);


--
-- Name: announcement_reads; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.announcement_reads (
    announcement_id bigint NOT NULL,
    student_id bigint NOT NULL,
    read_at timestamp with time zone NOT NULL
);


--
-- Name: announcements; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.announcements (
    id bigint NOT NULL,
    category character varying(12) NOT NULL,
    audience character varying(10) NOT NULL,
    title character varying(200) NOT NULL,
    body character varying(4000) NOT NULL,
    pinned boolean DEFAULT false NOT NULL,
    expires_on date,
    created_by bigint NOT NULL,
    created_at timestamp with time zone NOT NULL,
    removed_by bigint,
    removed_at timestamp with time zone,
    CONSTRAINT announcements_audience_check CHECK (((audience)::text = ANY ((ARRAY['ALL'::character varying, 'RESIDENTS'::character varying, 'BUILDINGS'::character varying])::text[]))),
    CONSTRAINT announcements_category_check CHECK (((category)::text = ANY ((ARRAY['REGISTRATION'::character varying, 'FINANCE'::character varying, 'RULES'::character varying, 'OPERATIONS'::character varying])::text[])))
);


--
-- Name: announcements_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.announcements_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: announcements_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.announcements_id_seq OWNED BY public.announcements.id;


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
-- Name: bank_reconciliation_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.bank_reconciliation_items (
    id bigint NOT NULL,
    reconciliation_id bigint NOT NULL,
    kind character varying(15) NOT NULL,
    status character varying(10) NOT NULL,
    day date NOT NULL,
    bank_day date,
    bank_reference character varying(100),
    bank_amount numeric(12,0),
    bank_content text,
    transaction_id bigint,
    note character varying(500),
    decided_by bigint,
    decided_at timestamp with time zone,
    CONSTRAINT bank_reconciliation_items_check CHECK ((((kind)::text = 'NOT_IN_BANK'::text) = (bank_amount IS NULL))),
    CONSTRAINT bank_reconciliation_items_check1 CHECK ((((kind)::text = 'MISSING'::text) OR (transaction_id IS NOT NULL))),
    CONSTRAINT bank_reconciliation_items_check2 CHECK ((((status)::text = 'CLOSED'::text) = (note IS NOT NULL))),
    CONSTRAINT bank_reconciliation_items_check3 CHECK ((((status)::text <> ALL ((ARRAY['RECORDED'::character varying, 'CLOSED'::character varying])::text[])) OR (decided_by IS NOT NULL))),
    CONSTRAINT bank_reconciliation_items_kind_check CHECK (((kind)::text = ANY ((ARRAY['MISSING'::character varying, 'NOT_IN_BANK'::character varying, 'AMOUNT_DIFFERS'::character varying])::text[]))),
    CONSTRAINT bank_reconciliation_items_status_check CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'RECORDED'::character varying, 'CLOSED'::character varying, 'REPLACED'::character varying])::text[])))
);


--
-- Name: bank_reconciliation_items_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.bank_reconciliation_items_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: bank_reconciliation_items_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.bank_reconciliation_items_id_seq OWNED BY public.bank_reconciliation_items.id;


--
-- Name: bank_reconciliations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.bank_reconciliations (
    id bigint NOT NULL,
    from_day date NOT NULL,
    to_day date NOT NULL,
    file_name character varying(200) NOT NULL,
    first_day date,
    last_day date,
    matched integer NOT NULL,
    outgoing integer NOT NULL,
    outside integer NOT NULL,
    created_by bigint NOT NULL,
    created_at timestamp with time zone NOT NULL,
    own_matched integer DEFAULT 0 NOT NULL,
    CONSTRAINT bank_reconciliations_check CHECK ((to_day >= from_day))
);


--
-- Name: bank_reconciliations_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.bank_reconciliations_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: bank_reconciliations_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.bank_reconciliations_id_seq OWNED BY public.bank_reconciliations.id;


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
    hold_until date,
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
    record_kind character varying(12) NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    used_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT capture_tokens_record_kind_check CHECK (((record_kind)::text = ANY ((ARRAY['CHECK_IN'::character varying, 'CHECK_OUT'::character varying, 'MAINTENANCE'::character varying])::text[])))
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
-- Name: check_run_photos; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.check_run_photos (
    run_room_id bigint NOT NULL,
    file_id uuid NOT NULL
);


--
-- Name: check_run_rooms; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.check_run_rooms (
    id bigint NOT NULL,
    run_id bigint NOT NULL,
    room_id bigint NOT NULL,
    status character varying(11) DEFAULT 'PENDING'::character varying NOT NULL,
    items jsonb DEFAULT '[]'::jsonb NOT NULL,
    note character varying(500),
    checked_at timestamp with time zone,
    checked_by bigint,
    CONSTRAINT check_run_rooms_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'DONE'::character varying, 'UNREACHABLE'::character varying])::text[])))
);


--
-- Name: check_run_rooms_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.check_run_rooms_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: check_run_rooms_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.check_run_rooms_id_seq OWNED BY public.check_run_rooms.id;


--
-- Name: check_runs; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.check_runs (
    id bigint NOT NULL,
    schedule_id bigint NOT NULL,
    starts_on date NOT NULL,
    due_on date NOT NULL,
    status character varying(9) DEFAULT 'OPEN'::character varying NOT NULL,
    follow_up_of bigint,
    created_at timestamp with time zone NOT NULL,
    submitted_at timestamp with time zone,
    submitted_by bigint,
    CONSTRAINT check_runs_status_check CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'SUBMITTED'::character varying])::text[])))
);


--
-- Name: check_runs_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.check_runs_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: check_runs_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.check_runs_id_seq OWNED BY public.check_runs.id;


--
-- Name: check_schedules; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.check_schedules (
    id bigint NOT NULL,
    name character varying(100) NOT NULL,
    building_id bigint NOT NULL,
    scope character varying(8) NOT NULL,
    repeat character varying(8) NOT NULL,
    first_on date NOT NULL,
    next_on date,
    days integer NOT NULL,
    status character varying(6) DEFAULT 'ACTIVE'::character varying NOT NULL,
    notified_on date,
    created_by bigint,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT check_schedules_days_check CHECK (((days >= 1) AND (days <= 30))),
    CONSTRAINT check_schedules_repeat_check CHECK (((repeat)::text = ANY ((ARRAY['ONCE'::character varying, 'WEEKLY'::character varying, 'MONTHLY'::character varying, 'TERMLY'::character varying])::text[]))),
    CONSTRAINT check_schedules_scope_check CHECK (((scope)::text = ANY ((ARRAY['ALL'::character varying, 'OCCUPIED'::character varying, 'EMPTY'::character varying])::text[]))),
    CONSTRAINT check_schedules_status_check CHECK (((status)::text = ANY ((ARRAY['ACTIVE'::character varying, 'PAUSED'::character varying, 'DONE'::character varying])::text[])))
);


--
-- Name: check_schedules_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.check_schedules_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: check_schedules_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.check_schedules_id_seq OWNED BY public.check_schedules.id;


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
-- Name: erasure_requests; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.erasure_requests (
    id bigint NOT NULL,
    student_id bigint NOT NULL,
    reason character varying(500),
    status character varying(9) DEFAULT 'PENDING'::character varying NOT NULL,
    requested_at timestamp with time zone NOT NULL,
    decided_by bigint,
    decided_at timestamp with time zone,
    note character varying(500),
    CONSTRAINT erasure_requests_check CHECK ((((status)::text = 'PENDING'::text) = (decided_at IS NULL))),
    CONSTRAINT erasure_requests_check1 CHECK ((((status)::text <> 'REJECTED'::text) OR (note IS NOT NULL))),
    CONSTRAINT erasure_requests_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'REJECTED'::character varying, 'COMPLETED'::character varying])::text[])))
);


--
-- Name: erasure_requests_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.erasure_requests_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: erasure_requests_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.erasure_requests_id_seq OWNED BY public.erasure_requests.id;


--
-- Name: family_day_buildings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.family_day_buildings (
    family_day_id bigint NOT NULL,
    building_id bigint NOT NULL
);


--
-- Name: family_day_guests; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.family_day_guests (
    id bigint NOT NULL,
    registration_id bigint NOT NULL,
    full_name character varying(100),
    relationship character varying(40),
    birth_year integer,
    checked_in_at timestamp with time zone,
    checked_in_by bigint,
    checked_out_at timestamp with time zone,
    checked_out_by bigint,
    CONSTRAINT family_day_guests_check CHECK (((checked_out_at IS NULL) OR (checked_in_at IS NOT NULL)))
);


--
-- Name: family_day_guests_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.family_day_guests_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: family_day_guests_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.family_day_guests_id_seq OWNED BY public.family_day_guests.id;


--
-- Name: family_day_registrations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.family_day_registrations (
    id bigint NOT NULL,
    family_day_id bigint NOT NULL,
    slot_id bigint NOT NULL,
    student_id bigint NOT NULL,
    created_at timestamp with time zone NOT NULL,
    cancelled_at timestamp with time zone,
    reminded_at timestamp with time zone
);


--
-- Name: family_day_registrations_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.family_day_registrations_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: family_day_registrations_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.family_day_registrations_id_seq OWNED BY public.family_day_registrations.id;


--
-- Name: family_day_slots; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.family_day_slots (
    id bigint NOT NULL,
    family_day_id bigint NOT NULL,
    starts_at timestamp with time zone NOT NULL,
    ends_at timestamp with time zone NOT NULL,
    capacity integer NOT NULL,
    CONSTRAINT family_day_slots_capacity_check CHECK (((capacity >= 1) AND (capacity <= 5000))),
    CONSTRAINT family_day_slots_check CHECK ((ends_at > starts_at))
);


--
-- Name: family_day_slots_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.family_day_slots_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: family_day_slots_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.family_day_slots_id_seq OWNED BY public.family_day_slots.id;


--
-- Name: family_days; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.family_days (
    id bigint NOT NULL,
    title character varying(120) NOT NULL,
    area character varying(200) NOT NULL,
    note character varying(2000),
    held_on date NOT NULL,
    registration_closes_at timestamp with time zone NOT NULL,
    max_guests integer NOT NULL,
    created_by bigint NOT NULL,
    created_at timestamp with time zone NOT NULL,
    cancelled_by bigint,
    cancelled_at timestamp with time zone,
    cancel_reason character varying(500),
    CONSTRAINT family_days_check CHECK (((cancelled_at IS NULL) = (cancel_reason IS NULL))),
    CONSTRAINT family_days_max_guests_check CHECK (((max_guests >= 1) AND (max_guests <= 10)))
);


--
-- Name: family_days_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.family_days_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: family_days_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.family_days_id_seq OWNED BY public.family_days.id;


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
-- Name: late_checkin_requests; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.late_checkin_requests (
    id bigint NOT NULL,
    student_id bigint NOT NULL,
    term_id bigint NOT NULL,
    reason character varying(500) NOT NULL,
    requested_on date NOT NULL,
    status character varying(8) DEFAULT 'PENDING'::character varying NOT NULL,
    approved_on date,
    decision_note character varying(500),
    created_by bigint,
    created_at timestamp with time zone NOT NULL,
    decided_by bigint,
    decided_at timestamp with time zone,
    CONSTRAINT late_checkin_requests_check CHECK (((approved_on IS NOT NULL) = ((status)::text = 'APPROVED'::text))),
    CONSTRAINT late_checkin_requests_status_check CHECK (((status)::text = ANY ((ARRAY['PENDING'::character varying, 'APPROVED'::character varying, 'REJECTED'::character varying])::text[])))
);


--
-- Name: late_checkin_requests_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.late_checkin_requests_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: late_checkin_requests_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.late_checkin_requests_id_seq OWNED BY public.late_checkin_requests.id;


--
-- Name: maintenance_request_events; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.maintenance_request_events (
    id bigint NOT NULL,
    request_id bigint NOT NULL,
    at timestamp with time zone NOT NULL,
    actor_id bigint,
    kind character varying(20) NOT NULL,
    note text,
    CONSTRAINT maintenance_request_events_kind_check CHECK (((kind)::text = ANY ((ARRAY['CREATED'::character varying, 'TAKEN'::character varying, 'ASSIGNED'::character varying, 'NOTE'::character varying, 'RESOLVED'::character varying, 'CONFIRMED'::character varying, 'REOPENED'::character varying, 'CANCELLED'::character varying, 'AUTO_CLOSED'::character varying, 'AUTO_ASSIGNED'::character varying, 'RELEASED'::character varying])::text[])))
);


--
-- Name: maintenance_request_events_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.maintenance_request_events_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: maintenance_request_events_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.maintenance_request_events_id_seq OWNED BY public.maintenance_request_events.id;


--
-- Name: maintenance_request_photos; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.maintenance_request_photos (
    request_id bigint NOT NULL,
    file_id uuid NOT NULL
);


--
-- Name: maintenance_requests; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.maintenance_requests (
    id bigint NOT NULL,
    room_id bigint NOT NULL,
    booking_id bigint,
    reporter_student_id bigint,
    category character varying(12) NOT NULL,
    urgency character varying(6) NOT NULL,
    description character varying(2000) NOT NULL,
    staff_may_enter boolean NOT NULL,
    status character varying(12) DEFAULT 'OPEN'::character varying NOT NULL,
    assignee_id bigint,
    cancel_reason text,
    created_at timestamp with time zone NOT NULL,
    resolved_at timestamp with time zone,
    confirm_by timestamp with time zone,
    closed_at timestamp with time zone,
    asset_id bigint,
    check_run_id bigint,
    CONSTRAINT ck_maintenance_requests_reporter CHECK (((booking_id IS NULL) = (reporter_student_id IS NULL))),
    CONSTRAINT maintenance_requests_category_check CHECK (((category)::text = ANY ((ARRAY['ELECTRICAL'::character varying, 'PLUMBING'::character varying, 'FURNITURE'::character varying, 'OTHER'::character varying])::text[]))),
    CONSTRAINT maintenance_requests_status_check CHECK (((status)::text = ANY ((ARRAY['OPEN'::character varying, 'IN_PROGRESS'::character varying, 'RESOLVED'::character varying, 'CLOSED'::character varying, 'CANCELLED'::character varying])::text[]))),
    CONSTRAINT maintenance_requests_urgency_check CHECK (((urgency)::text = ANY ((ARRAY['NORMAL'::character varying, 'URGENT'::character varying])::text[])))
);


--
-- Name: maintenance_requests_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.maintenance_requests_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: maintenance_requests_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.maintenance_requests_id_seq OWNED BY public.maintenance_requests.id;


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
-- Name: past_term_rooms; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.past_term_rooms (
    past_term_id bigint NOT NULL,
    room_type_id bigint NOT NULL,
    gender character varying(10) NOT NULL,
    beds integer NOT NULL,
    residents integer NOT NULL,
    renewals integer,
    CONSTRAINT past_term_rooms_beds_check CHECK ((beds >= 0)),
    CONSTRAINT past_term_rooms_check CHECK (((renewals >= 0) AND (renewals <= residents))),
    CONSTRAINT past_term_rooms_gender_check CHECK (((gender)::text = ANY ((ARRAY['MALE'::character varying, 'FEMALE'::character varying])::text[]))),
    CONSTRAINT past_term_rooms_residents_check CHECK ((residents >= 0))
);


--
-- Name: past_terms; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.past_terms (
    id bigint NOT NULL,
    season character varying(10) NOT NULL,
    year integer NOT NULL,
    late_percent numeric(4,1),
    source character varying(200) NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by bigint,
    CONSTRAINT past_terms_late_percent_check CHECK (((late_percent >= (0)::numeric) AND (late_percent <= (100)::numeric))),
    CONSTRAINT past_terms_season_check CHECK (((season)::text = ANY ((ARRAY['SPRING'::character varying, 'SUMMER'::character varying, 'FALL'::character varying])::text[]))),
    CONSTRAINT past_terms_year_check CHECK (((year >= 2000) AND (year <= 2100)))
);


--
-- Name: past_terms_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.past_terms_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: past_terms_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.past_terms_id_seq OWNED BY public.past_terms.id;


--
-- Name: payment_reports; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.payment_reports (
    id bigint NOT NULL,
    invoice_id bigint NOT NULL,
    student_id bigint NOT NULL,
    amount numeric(12,0) NOT NULL,
    transferred_on date NOT NULL,
    reference character varying(60),
    status character varying(8) DEFAULT 'WAITING'::character varying NOT NULL,
    previous_hold timestamp with time zone,
    reject_reason character varying(500),
    decided_by bigint,
    decided_at timestamp with time zone,
    created_at timestamp with time zone NOT NULL,
    CONSTRAINT payment_reports_amount_check CHECK ((amount > (0)::numeric)),
    CONSTRAINT payment_reports_check CHECK (((reject_reason IS NOT NULL) = ((status)::text = 'REJECTED'::text))),
    CONSTRAINT payment_reports_status_check CHECK (((status)::text = ANY ((ARRAY['WAITING'::character varying, 'RECEIVED'::character varying, 'REJECTED'::character varying])::text[])))
);


--
-- Name: payment_reports_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.payment_reports_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: payment_reports_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.payment_reports_id_seq OWNED BY public.payment_reports.id;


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
-- Name: privacy_notice_reads; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.privacy_notice_reads (
    student_id bigint NOT NULL,
    version character varying(20) NOT NULL,
    read_at timestamp with time zone NOT NULL
);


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
    move_in_on date,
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
-- Name: room_asset_events; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.room_asset_events (
    id bigint NOT NULL,
    asset_id bigint NOT NULL,
    at timestamp with time zone NOT NULL,
    actor_id bigint,
    kind character varying(10) NOT NULL,
    from_condition character varying(10),
    to_condition character varying(10),
    source character varying(12) NOT NULL,
    source_id bigint,
    note text,
    CONSTRAINT room_asset_events_kind_check CHECK (((kind)::text = ANY ((ARRAY['ADDED'::character varying, 'CONDITION'::character varying, 'REMOVED'::character varying])::text[]))),
    CONSTRAINT room_asset_events_source_check CHECK (((source)::text = ANY ((ARRAY['MANUAL'::character varying, 'INSPECTION'::character varying, 'MAINTENANCE'::character varying, 'CHECK'::character varying])::text[])))
);


--
-- Name: room_asset_events_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.room_asset_events_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: room_asset_events_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.room_asset_events_id_seq OWNED BY public.room_asset_events.id;


--
-- Name: room_assets; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.room_assets (
    id bigint NOT NULL,
    room_id bigint NOT NULL,
    bed_space_id bigint,
    item_id bigint NOT NULL,
    condition character varying(10) DEFAULT 'OK'::character varying NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    removed_at timestamp with time zone,
    CONSTRAINT room_assets_condition_check CHECK (((condition)::text = ANY ((ARRAY['OK'::character varying, 'DAMAGED'::character varying, 'MISSING'::character varying])::text[])))
);


--
-- Name: room_assets_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.room_assets_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: room_assets_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.room_assets_id_seq OWNED BY public.room_assets.id;


--
-- Name: room_change_requests; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.room_change_requests (
    id bigint NOT NULL,
    kind character varying(4) NOT NULL,
    term_id bigint NOT NULL,
    student_id bigint NOT NULL,
    booking_id bigint NOT NULL,
    bed_space_id bigint NOT NULL,
    partner_student_id bigint,
    partner_booking_id bigint,
    partner_bed_space_id bigint,
    wanted_room_type_id bigint,
    reason character varying(500) NOT NULL,
    status character varying(10) NOT NULL,
    respond_by timestamp with time zone,
    decided_by bigint,
    decided_at timestamp with time zone,
    decision_note character varying(500),
    new_booking_id bigint,
    partner_new_booking_id bigint,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL,
    CONSTRAINT room_change_requests_check CHECK (
CASE kind
    WHEN 'SWAP'::text THEN ((partner_student_id IS NOT NULL) AND (partner_booking_id IS NOT NULL) AND (partner_bed_space_id IS NOT NULL) AND (respond_by IS NOT NULL) AND (wanted_room_type_id IS NULL))
    ELSE ((partner_student_id IS NULL) AND (partner_booking_id IS NULL) AND (partner_bed_space_id IS NULL) AND (respond_by IS NULL) AND ((status)::text <> ALL ((ARRAY['INVITED'::character varying, 'DECLINED'::character varying, 'EXPIRED'::character varying])::text[])))
END),
    CONSTRAINT room_change_requests_check1 CHECK ((partner_student_id <> student_id)),
    CONSTRAINT room_change_requests_kind_check CHECK (((kind)::text = ANY ((ARRAY['MOVE'::character varying, 'SWAP'::character varying])::text[]))),
    CONSTRAINT room_change_requests_status_check CHECK (((status)::text = ANY ((ARRAY['INVITED'::character varying, 'PENDING'::character varying, 'APPROVED'::character varying, 'REJECTED'::character varying, 'DECLINED'::character varying, 'EXPIRED'::character varying, 'CANCELLED'::character varying])::text[])))
);


--
-- Name: room_change_requests_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.room_change_requests_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: room_change_requests_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.room_change_requests_id_seq OWNED BY public.room_change_requests.id;


--
-- Name: room_type_items; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.room_type_items (
    room_type_id bigint NOT NULL,
    item_id bigint NOT NULL
);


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
-- Name: staff_buildings; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.staff_buildings (
    user_id bigint NOT NULL,
    building_id bigint NOT NULL
);


--
-- Name: staff_schedules; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.staff_schedules (
    id bigint NOT NULL,
    user_id bigint NOT NULL,
    week_start date NOT NULL,
    is_template boolean NOT NULL,
    CONSTRAINT staff_schedules_week_start_check CHECK ((EXTRACT(isodow FROM week_start) = (1)::numeric))
);


--
-- Name: staff_schedules_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.staff_schedules_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: staff_schedules_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.staff_schedules_id_seq OWNED BY public.staff_schedules.id;


--
-- Name: staff_shifts; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.staff_shifts (
    id bigint NOT NULL,
    schedule_id bigint NOT NULL,
    weekday smallint NOT NULL,
    starts_at time without time zone NOT NULL,
    ends_at time without time zone NOT NULL,
    CONSTRAINT staff_shifts_check CHECK ((starts_at <> ends_at)),
    CONSTRAINT staff_shifts_weekday_check CHECK (((weekday >= 1) AND (weekday <= 7)))
);


--
-- Name: staff_shifts_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.staff_shifts_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: staff_shifts_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.staff_shifts_id_seq OWNED BY public.staff_shifts.id;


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
    erased_at timestamp with time zone,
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
-- Name: term_beds; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.term_beds (
    term_id bigint NOT NULL,
    room_type_id bigint NOT NULL,
    gender character varying(10) NOT NULL,
    beds integer NOT NULL,
    CONSTRAINT term_beds_beds_check CHECK ((beds >= 0)),
    CONSTRAINT term_beds_gender_check CHECK (((gender)::text = ANY ((ARRAY['MALE'::character varying, 'FEMALE'::character varying])::text[])))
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
-- Name: terminations; Type: TABLE; Schema: public; Owner: -
--

CREATE TABLE public.terminations (
    id bigint NOT NULL,
    booking_id bigint NOT NULL,
    reason character varying(20) NOT NULL,
    note character varying(500) NOT NULL,
    leave_by date NOT NULL,
    created_by bigint NOT NULL,
    created_at timestamp with time zone NOT NULL,
    cancelled_by bigint,
    cancelled_at timestamp with time zone,
    cancel_reason character varying(500),
    CONSTRAINT terminations_reason_check CHECK (((reason)::text = ANY ((ARRAY['DISCIPLINE'::character varying, 'SCHOOL'::character varying])::text[])))
);


--
-- Name: terminations_id_seq; Type: SEQUENCE; Schema: public; Owner: -
--

CREATE SEQUENCE public.terminations_id_seq
    START WITH 1
    INCREMENT BY 1
    NO MINVALUE
    NO MAXVALUE
    CACHE 1;


--
-- Name: terminations_id_seq; Type: SEQUENCE OWNED BY; Schema: public; Owner: -
--

ALTER SEQUENCE public.terminations_id_seq OWNED BY public.terminations.id;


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
-- Name: announcements id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcements ALTER COLUMN id SET DEFAULT nextval('public.announcements_id_seq'::regclass);


--
-- Name: audit_checks id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_checks ALTER COLUMN id SET DEFAULT nextval('public.audit_checks_id_seq'::regclass);


--
-- Name: audit_log id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.audit_log ALTER COLUMN id SET DEFAULT nextval('public.audit_log_id_seq'::regclass);


--
-- Name: bank_reconciliation_items id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bank_reconciliation_items ALTER COLUMN id SET DEFAULT nextval('public.bank_reconciliation_items_id_seq'::regclass);


--
-- Name: bank_reconciliations id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bank_reconciliations ALTER COLUMN id SET DEFAULT nextval('public.bank_reconciliations_id_seq'::regclass);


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
-- Name: check_run_rooms id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_run_rooms ALTER COLUMN id SET DEFAULT nextval('public.check_run_rooms_id_seq'::regclass);


--
-- Name: check_runs id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_runs ALTER COLUMN id SET DEFAULT nextval('public.check_runs_id_seq'::regclass);


--
-- Name: check_schedules id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_schedules ALTER COLUMN id SET DEFAULT nextval('public.check_schedules_id_seq'::regclass);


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
-- Name: erasure_requests id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.erasure_requests ALTER COLUMN id SET DEFAULT nextval('public.erasure_requests_id_seq'::regclass);


--
-- Name: family_day_guests id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_day_guests ALTER COLUMN id SET DEFAULT nextval('public.family_day_guests_id_seq'::regclass);


--
-- Name: family_day_registrations id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_day_registrations ALTER COLUMN id SET DEFAULT nextval('public.family_day_registrations_id_seq'::regclass);


--
-- Name: family_day_slots id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_day_slots ALTER COLUMN id SET DEFAULT nextval('public.family_day_slots_id_seq'::regclass);


--
-- Name: family_days id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_days ALTER COLUMN id SET DEFAULT nextval('public.family_days_id_seq'::regclass);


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
-- Name: late_checkin_requests id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.late_checkin_requests ALTER COLUMN id SET DEFAULT nextval('public.late_checkin_requests_id_seq'::regclass);


--
-- Name: maintenance_request_events id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_request_events ALTER COLUMN id SET DEFAULT nextval('public.maintenance_request_events_id_seq'::regclass);


--
-- Name: maintenance_requests id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_requests ALTER COLUMN id SET DEFAULT nextval('public.maintenance_requests_id_seq'::regclass);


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
-- Name: past_terms id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.past_terms ALTER COLUMN id SET DEFAULT nextval('public.past_terms_id_seq'::regclass);


--
-- Name: payment_reports id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_reports ALTER COLUMN id SET DEFAULT nextval('public.payment_reports_id_seq'::regclass);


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
-- Name: room_asset_events id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_asset_events ALTER COLUMN id SET DEFAULT nextval('public.room_asset_events_id_seq'::regclass);


--
-- Name: room_assets id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_assets ALTER COLUMN id SET DEFAULT nextval('public.room_assets_id_seq'::regclass);


--
-- Name: room_change_requests id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_change_requests ALTER COLUMN id SET DEFAULT nextval('public.room_change_requests_id_seq'::regclass);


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
-- Name: staff_schedules id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_schedules ALTER COLUMN id SET DEFAULT nextval('public.staff_schedules_id_seq'::regclass);


--
-- Name: staff_shifts id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_shifts ALTER COLUMN id SET DEFAULT nextval('public.staff_shifts_id_seq'::regclass);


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
-- Name: terminations id; Type: DEFAULT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.terminations ALTER COLUMN id SET DEFAULT nextval('public.terminations_id_seq'::regclass);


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
-- Name: announcement_buildings announcement_buildings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcement_buildings
    ADD CONSTRAINT announcement_buildings_pkey PRIMARY KEY (announcement_id, building_id);


--
-- Name: announcement_reads announcement_reads_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcement_reads
    ADD CONSTRAINT announcement_reads_pkey PRIMARY KEY (announcement_id, student_id);


--
-- Name: announcements announcements_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcements
    ADD CONSTRAINT announcements_pkey PRIMARY KEY (id);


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
-- Name: bank_reconciliation_items bank_reconciliation_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bank_reconciliation_items
    ADD CONSTRAINT bank_reconciliation_items_pkey PRIMARY KEY (id);


--
-- Name: bank_reconciliations bank_reconciliations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bank_reconciliations
    ADD CONSTRAINT bank_reconciliations_pkey PRIMARY KEY (id);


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
-- Name: check_run_photos check_run_photos_file_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_run_photos
    ADD CONSTRAINT check_run_photos_file_id_key UNIQUE (file_id);


--
-- Name: check_run_photos check_run_photos_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_run_photos
    ADD CONSTRAINT check_run_photos_pkey PRIMARY KEY (run_room_id, file_id);


--
-- Name: check_run_rooms check_run_rooms_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_run_rooms
    ADD CONSTRAINT check_run_rooms_pkey PRIMARY KEY (id);


--
-- Name: check_run_rooms check_run_rooms_run_id_room_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_run_rooms
    ADD CONSTRAINT check_run_rooms_run_id_room_id_key UNIQUE (run_id, room_id);


--
-- Name: check_runs check_runs_follow_up_of_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_runs
    ADD CONSTRAINT check_runs_follow_up_of_key UNIQUE (follow_up_of);


--
-- Name: check_runs check_runs_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_runs
    ADD CONSTRAINT check_runs_pkey PRIMARY KEY (id);


--
-- Name: check_schedules check_schedules_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_schedules
    ADD CONSTRAINT check_schedules_pkey PRIMARY KEY (id);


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
-- Name: erasure_requests erasure_requests_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.erasure_requests
    ADD CONSTRAINT erasure_requests_pkey PRIMARY KEY (id);


--
-- Name: family_day_buildings family_day_buildings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_day_buildings
    ADD CONSTRAINT family_day_buildings_pkey PRIMARY KEY (family_day_id, building_id);


--
-- Name: family_day_guests family_day_guests_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_day_guests
    ADD CONSTRAINT family_day_guests_pkey PRIMARY KEY (id);


--
-- Name: family_day_registrations family_day_registrations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_day_registrations
    ADD CONSTRAINT family_day_registrations_pkey PRIMARY KEY (id);


--
-- Name: family_day_slots family_day_slots_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_day_slots
    ADD CONSTRAINT family_day_slots_pkey PRIMARY KEY (id);


--
-- Name: family_days family_days_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_days
    ADD CONSTRAINT family_days_pkey PRIMARY KEY (id);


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
-- Name: late_checkin_requests late_checkin_requests_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.late_checkin_requests
    ADD CONSTRAINT late_checkin_requests_pkey PRIMARY KEY (id);


--
-- Name: late_checkin_requests late_checkin_requests_student_id_term_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.late_checkin_requests
    ADD CONSTRAINT late_checkin_requests_student_id_term_id_key UNIQUE (student_id, term_id);


--
-- Name: maintenance_request_events maintenance_request_events_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_request_events
    ADD CONSTRAINT maintenance_request_events_pkey PRIMARY KEY (id);


--
-- Name: maintenance_request_photos maintenance_request_photos_file_id_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_request_photos
    ADD CONSTRAINT maintenance_request_photos_file_id_key UNIQUE (file_id);


--
-- Name: maintenance_request_photos maintenance_request_photos_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_request_photos
    ADD CONSTRAINT maintenance_request_photos_pkey PRIMARY KEY (request_id, file_id);


--
-- Name: maintenance_requests maintenance_requests_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_requests
    ADD CONSTRAINT maintenance_requests_pkey PRIMARY KEY (id);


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
-- Name: past_term_rooms past_term_rooms_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.past_term_rooms
    ADD CONSTRAINT past_term_rooms_pkey PRIMARY KEY (past_term_id, room_type_id, gender);


--
-- Name: past_terms past_terms_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.past_terms
    ADD CONSTRAINT past_terms_pkey PRIMARY KEY (id);


--
-- Name: past_terms past_terms_season_year_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.past_terms
    ADD CONSTRAINT past_terms_season_year_key UNIQUE (season, year);


--
-- Name: payment_reports payment_reports_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_reports
    ADD CONSTRAINT payment_reports_pkey PRIMARY KEY (id);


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
-- Name: privacy_notice_reads privacy_notice_reads_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.privacy_notice_reads
    ADD CONSTRAINT privacy_notice_reads_pkey PRIMARY KEY (student_id, version);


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
-- Name: room_asset_events room_asset_events_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_asset_events
    ADD CONSTRAINT room_asset_events_pkey PRIMARY KEY (id);


--
-- Name: room_assets room_assets_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_assets
    ADD CONSTRAINT room_assets_pkey PRIMARY KEY (id);


--
-- Name: room_change_requests room_change_requests_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_change_requests
    ADD CONSTRAINT room_change_requests_pkey PRIMARY KEY (id);


--
-- Name: room_type_items room_type_items_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_type_items
    ADD CONSTRAINT room_type_items_pkey PRIMARY KEY (room_type_id, item_id);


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
-- Name: staff_buildings staff_buildings_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_buildings
    ADD CONSTRAINT staff_buildings_pkey PRIMARY KEY (user_id, building_id);


--
-- Name: staff_schedules staff_schedules_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_schedules
    ADD CONSTRAINT staff_schedules_pkey PRIMARY KEY (id);


--
-- Name: staff_schedules staff_schedules_user_id_week_start_is_template_key; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_schedules
    ADD CONSTRAINT staff_schedules_user_id_week_start_is_template_key UNIQUE (user_id, week_start, is_template);


--
-- Name: staff_shifts staff_shifts_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_shifts
    ADD CONSTRAINT staff_shifts_pkey PRIMARY KEY (id);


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
-- Name: term_beds term_beds_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_beds
    ADD CONSTRAINT term_beds_pkey PRIMARY KEY (term_id, room_type_id, gender);


--
-- Name: term_room_prices term_room_prices_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_room_prices
    ADD CONSTRAINT term_room_prices_pkey PRIMARY KEY (term_id, room_type_id);


--
-- Name: terminations terminations_pkey; Type: CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.terminations
    ADD CONSTRAINT terminations_pkey PRIMARY KEY (id);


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
-- Name: ix_announcement_reads_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_announcement_reads_student ON public.announcement_reads USING btree (student_id);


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
-- Name: ix_bank_reconciliation_items_open; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_bank_reconciliation_items_open ON public.bank_reconciliation_items USING btree (day) WHERE ((status)::text = 'OPEN'::text);


--
-- Name: ix_bank_reconciliation_items_run; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_bank_reconciliation_items_run ON public.bank_reconciliation_items USING btree (reconciliation_id);


--
-- Name: ix_bookings_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_bookings_student ON public.bookings USING btree (student_id);


--
-- Name: ix_bookings_term_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_bookings_term_student ON public.bookings USING btree (term_id, student_id);


--
-- Name: ix_check_run_rooms_room; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_check_run_rooms_room ON public.check_run_rooms USING btree (room_id);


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
-- Name: ix_erasure_requests_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_erasure_requests_student ON public.erasure_requests USING btree (student_id);


--
-- Name: ix_family_day_guests_registration; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_family_day_guests_registration ON public.family_day_guests USING btree (registration_id);


--
-- Name: ix_family_day_registrations_slot; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_family_day_registrations_slot ON public.family_day_registrations USING btree (slot_id);


--
-- Name: ix_family_day_registrations_student; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_family_day_registrations_student ON public.family_day_registrations USING btree (student_id);


--
-- Name: ix_family_day_slots_day; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_family_day_slots_day ON public.family_day_slots USING btree (family_day_id);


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
-- Name: ix_late_checkin_pending; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_late_checkin_pending ON public.late_checkin_requests USING btree (term_id) WHERE ((status)::text = 'PENDING'::text);


--
-- Name: ix_maintenance_request_events_request; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_maintenance_request_events_request ON public.maintenance_request_events USING btree (request_id, id);


--
-- Name: ix_maintenance_requests_asset; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_maintenance_requests_asset ON public.maintenance_requests USING btree (asset_id) WHERE (asset_id IS NOT NULL);


--
-- Name: ix_maintenance_requests_reporter; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_maintenance_requests_reporter ON public.maintenance_requests USING btree (reporter_student_id);


--
-- Name: ix_maintenance_requests_status_room; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_maintenance_requests_status_room ON public.maintenance_requests USING btree (status, room_id);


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
-- Name: ix_payment_reports_invoice; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_payment_reports_invoice ON public.payment_reports USING btree (invoice_id);


--
-- Name: ix_payment_transactions_invoice; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_payment_transactions_invoice ON public.payment_transactions USING btree (invoice_id);


--
-- Name: ix_payment_transactions_received; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_payment_transactions_received ON public.payment_transactions USING btree (received_at) WHERE (invoice_id IS NOT NULL);


--
-- Name: ix_payment_transactions_reference; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_payment_transactions_reference ON public.payment_transactions USING btree (upper(replace((raw ->> 'referenceCode'::text), ' '::text, ''::text)));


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
-- Name: ix_room_asset_events_asset; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_room_asset_events_asset ON public.room_asset_events USING btree (asset_id, id);


--
-- Name: ix_room_assets_item; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_room_assets_item ON public.room_assets USING btree (item_id);


--
-- Name: ix_room_assets_room; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_room_assets_room ON public.room_assets USING btree (room_id);


--
-- Name: ix_room_change_partner; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_room_change_partner ON public.room_change_requests USING btree (partner_student_id);


--
-- Name: ix_room_change_status; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_room_change_status ON public.room_change_requests USING btree (status, id);


--
-- Name: ix_rooms_room_type; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_rooms_room_type ON public.rooms USING btree (room_type_id);


--
-- Name: ix_staff_buildings_building; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_staff_buildings_building ON public.staff_buildings USING btree (building_id);


--
-- Name: ix_staff_shifts_schedule; Type: INDEX; Schema: public; Owner: -
--

CREATE INDEX ix_staff_shifts_schedule ON public.staff_shifts USING btree (schedule_id);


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
-- Name: ux_check_runs_open; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_check_runs_open ON public.check_runs USING btree (schedule_id) WHERE (((status)::text = 'OPEN'::text) AND (follow_up_of IS NULL));


--
-- Name: ux_deposits_held; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_deposits_held ON public.deposits USING btree (student_id) WHERE ((status)::text = 'HELD'::text);


--
-- Name: ux_erasure_requests_pending; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_erasure_requests_pending ON public.erasure_requests USING btree (student_id) WHERE ((status)::text = 'PENDING'::text);


--
-- Name: ux_family_day_registration_live; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_family_day_registration_live ON public.family_day_registrations USING btree (family_day_id, student_id) WHERE (cancelled_at IS NULL);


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
-- Name: ux_payment_reports_waiting; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_payment_reports_waiting ON public.payment_reports USING btree (invoice_id) WHERE ((status)::text = 'WAITING'::text);


--
-- Name: ux_room_assets_bed; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_room_assets_bed ON public.room_assets USING btree (bed_space_id, item_id) WHERE ((removed_at IS NULL) AND (bed_space_id IS NOT NULL));


--
-- Name: ux_room_assets_room; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_room_assets_room ON public.room_assets USING btree (room_id, item_id) WHERE ((removed_at IS NULL) AND (bed_space_id IS NULL));


--
-- Name: ux_room_change_open; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_room_change_open ON public.room_change_requests USING btree (student_id) WHERE ((status)::text = ANY ((ARRAY['INVITED'::character varying, 'PENDING'::character varying])::text[]));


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
-- Name: ux_terminations_booking; Type: INDEX; Schema: public; Owner: -
--

CREATE UNIQUE INDEX ux_terminations_booking ON public.terminations USING btree (booking_id) WHERE (cancelled_at IS NULL);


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
-- Name: announcement_buildings announcement_buildings_announcement_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcement_buildings
    ADD CONSTRAINT announcement_buildings_announcement_id_fkey FOREIGN KEY (announcement_id) REFERENCES public.announcements(id);


--
-- Name: announcement_buildings announcement_buildings_building_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcement_buildings
    ADD CONSTRAINT announcement_buildings_building_id_fkey FOREIGN KEY (building_id) REFERENCES public.buildings(id);


--
-- Name: announcement_reads announcement_reads_announcement_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcement_reads
    ADD CONSTRAINT announcement_reads_announcement_id_fkey FOREIGN KEY (announcement_id) REFERENCES public.announcements(id);


--
-- Name: announcement_reads announcement_reads_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcement_reads
    ADD CONSTRAINT announcement_reads_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id) ON DELETE CASCADE;


--
-- Name: announcements announcements_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcements
    ADD CONSTRAINT announcements_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id);


--
-- Name: announcements announcements_removed_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.announcements
    ADD CONSTRAINT announcements_removed_by_fkey FOREIGN KEY (removed_by) REFERENCES public.users(id);


--
-- Name: bank_reconciliation_items bank_reconciliation_items_decided_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bank_reconciliation_items
    ADD CONSTRAINT bank_reconciliation_items_decided_by_fkey FOREIGN KEY (decided_by) REFERENCES public.users(id);


--
-- Name: bank_reconciliation_items bank_reconciliation_items_reconciliation_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bank_reconciliation_items
    ADD CONSTRAINT bank_reconciliation_items_reconciliation_id_fkey FOREIGN KEY (reconciliation_id) REFERENCES public.bank_reconciliations(id) ON DELETE CASCADE;


--
-- Name: bank_reconciliation_items bank_reconciliation_items_transaction_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bank_reconciliation_items
    ADD CONSTRAINT bank_reconciliation_items_transaction_id_fkey FOREIGN KEY (transaction_id) REFERENCES public.payment_transactions(id);


--
-- Name: bank_reconciliations bank_reconciliations_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.bank_reconciliations
    ADD CONSTRAINT bank_reconciliations_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id);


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
-- Name: check_run_photos check_run_photos_file_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_run_photos
    ADD CONSTRAINT check_run_photos_file_id_fkey FOREIGN KEY (file_id) REFERENCES public.uploaded_files(id);


--
-- Name: check_run_photos check_run_photos_run_room_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_run_photos
    ADD CONSTRAINT check_run_photos_run_room_id_fkey FOREIGN KEY (run_room_id) REFERENCES public.check_run_rooms(id) ON DELETE CASCADE;


--
-- Name: check_run_rooms check_run_rooms_checked_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_run_rooms
    ADD CONSTRAINT check_run_rooms_checked_by_fkey FOREIGN KEY (checked_by) REFERENCES public.users(id);


--
-- Name: check_run_rooms check_run_rooms_room_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_run_rooms
    ADD CONSTRAINT check_run_rooms_room_id_fkey FOREIGN KEY (room_id) REFERENCES public.rooms(id) ON DELETE CASCADE;


--
-- Name: check_run_rooms check_run_rooms_run_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_run_rooms
    ADD CONSTRAINT check_run_rooms_run_id_fkey FOREIGN KEY (run_id) REFERENCES public.check_runs(id);


--
-- Name: check_runs check_runs_follow_up_of_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_runs
    ADD CONSTRAINT check_runs_follow_up_of_fkey FOREIGN KEY (follow_up_of) REFERENCES public.check_runs(id);


--
-- Name: check_runs check_runs_schedule_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_runs
    ADD CONSTRAINT check_runs_schedule_id_fkey FOREIGN KEY (schedule_id) REFERENCES public.check_schedules(id);


--
-- Name: check_runs check_runs_submitted_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_runs
    ADD CONSTRAINT check_runs_submitted_by_fkey FOREIGN KEY (submitted_by) REFERENCES public.users(id);


--
-- Name: check_schedules check_schedules_building_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_schedules
    ADD CONSTRAINT check_schedules_building_id_fkey FOREIGN KEY (building_id) REFERENCES public.buildings(id);


--
-- Name: check_schedules check_schedules_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.check_schedules
    ADD CONSTRAINT check_schedules_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id);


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
-- Name: erasure_requests erasure_requests_decided_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.erasure_requests
    ADD CONSTRAINT erasure_requests_decided_by_fkey FOREIGN KEY (decided_by) REFERENCES public.users(id);


--
-- Name: erasure_requests erasure_requests_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.erasure_requests
    ADD CONSTRAINT erasure_requests_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: family_day_buildings family_day_buildings_building_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_day_buildings
    ADD CONSTRAINT family_day_buildings_building_id_fkey FOREIGN KEY (building_id) REFERENCES public.buildings(id);


--
-- Name: family_day_buildings family_day_buildings_family_day_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_day_buildings
    ADD CONSTRAINT family_day_buildings_family_day_id_fkey FOREIGN KEY (family_day_id) REFERENCES public.family_days(id);


--
-- Name: family_day_guests family_day_guests_checked_in_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_day_guests
    ADD CONSTRAINT family_day_guests_checked_in_by_fkey FOREIGN KEY (checked_in_by) REFERENCES public.users(id);


--
-- Name: family_day_guests family_day_guests_checked_out_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_day_guests
    ADD CONSTRAINT family_day_guests_checked_out_by_fkey FOREIGN KEY (checked_out_by) REFERENCES public.users(id);


--
-- Name: family_day_guests family_day_guests_registration_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_day_guests
    ADD CONSTRAINT family_day_guests_registration_id_fkey FOREIGN KEY (registration_id) REFERENCES public.family_day_registrations(id);


--
-- Name: family_day_registrations family_day_registrations_family_day_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_day_registrations
    ADD CONSTRAINT family_day_registrations_family_day_id_fkey FOREIGN KEY (family_day_id) REFERENCES public.family_days(id);


--
-- Name: family_day_registrations family_day_registrations_slot_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_day_registrations
    ADD CONSTRAINT family_day_registrations_slot_id_fkey FOREIGN KEY (slot_id) REFERENCES public.family_day_slots(id);


--
-- Name: family_day_registrations family_day_registrations_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_day_registrations
    ADD CONSTRAINT family_day_registrations_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: family_day_slots family_day_slots_family_day_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_day_slots
    ADD CONSTRAINT family_day_slots_family_day_id_fkey FOREIGN KEY (family_day_id) REFERENCES public.family_days(id);


--
-- Name: family_days family_days_cancelled_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_days
    ADD CONSTRAINT family_days_cancelled_by_fkey FOREIGN KEY (cancelled_by) REFERENCES public.users(id);


--
-- Name: family_days family_days_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.family_days
    ADD CONSTRAINT family_days_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id);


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
-- Name: late_checkin_requests late_checkin_requests_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.late_checkin_requests
    ADD CONSTRAINT late_checkin_requests_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id);


--
-- Name: late_checkin_requests late_checkin_requests_decided_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.late_checkin_requests
    ADD CONSTRAINT late_checkin_requests_decided_by_fkey FOREIGN KEY (decided_by) REFERENCES public.users(id);


--
-- Name: late_checkin_requests late_checkin_requests_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.late_checkin_requests
    ADD CONSTRAINT late_checkin_requests_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: late_checkin_requests late_checkin_requests_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.late_checkin_requests
    ADD CONSTRAINT late_checkin_requests_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.academic_terms(id);


--
-- Name: maintenance_request_events maintenance_request_events_actor_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_request_events
    ADD CONSTRAINT maintenance_request_events_actor_id_fkey FOREIGN KEY (actor_id) REFERENCES public.users(id);


--
-- Name: maintenance_request_events maintenance_request_events_request_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_request_events
    ADD CONSTRAINT maintenance_request_events_request_id_fkey FOREIGN KEY (request_id) REFERENCES public.maintenance_requests(id) ON DELETE CASCADE;


--
-- Name: maintenance_request_photos maintenance_request_photos_file_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_request_photos
    ADD CONSTRAINT maintenance_request_photos_file_id_fkey FOREIGN KEY (file_id) REFERENCES public.uploaded_files(id);


--
-- Name: maintenance_request_photos maintenance_request_photos_request_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_request_photos
    ADD CONSTRAINT maintenance_request_photos_request_id_fkey FOREIGN KEY (request_id) REFERENCES public.maintenance_requests(id) ON DELETE CASCADE;


--
-- Name: maintenance_requests maintenance_requests_asset_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_requests
    ADD CONSTRAINT maintenance_requests_asset_id_fkey FOREIGN KEY (asset_id) REFERENCES public.room_assets(id) ON DELETE SET NULL;


--
-- Name: maintenance_requests maintenance_requests_assignee_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_requests
    ADD CONSTRAINT maintenance_requests_assignee_id_fkey FOREIGN KEY (assignee_id) REFERENCES public.users(id);


--
-- Name: maintenance_requests maintenance_requests_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_requests
    ADD CONSTRAINT maintenance_requests_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: maintenance_requests maintenance_requests_check_run_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_requests
    ADD CONSTRAINT maintenance_requests_check_run_id_fkey FOREIGN KEY (check_run_id) REFERENCES public.check_runs(id);


--
-- Name: maintenance_requests maintenance_requests_reporter_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_requests
    ADD CONSTRAINT maintenance_requests_reporter_student_id_fkey FOREIGN KEY (reporter_student_id) REFERENCES public.students(id);


--
-- Name: maintenance_requests maintenance_requests_room_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.maintenance_requests
    ADD CONSTRAINT maintenance_requests_room_id_fkey FOREIGN KEY (room_id) REFERENCES public.rooms(id);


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
-- Name: past_term_rooms past_term_rooms_past_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.past_term_rooms
    ADD CONSTRAINT past_term_rooms_past_term_id_fkey FOREIGN KEY (past_term_id) REFERENCES public.past_terms(id) ON DELETE CASCADE;


--
-- Name: past_term_rooms past_term_rooms_room_type_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.past_term_rooms
    ADD CONSTRAINT past_term_rooms_room_type_id_fkey FOREIGN KEY (room_type_id) REFERENCES public.room_types(id);


--
-- Name: payment_reports payment_reports_decided_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_reports
    ADD CONSTRAINT payment_reports_decided_by_fkey FOREIGN KEY (decided_by) REFERENCES public.users(id);


--
-- Name: payment_reports payment_reports_invoice_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_reports
    ADD CONSTRAINT payment_reports_invoice_id_fkey FOREIGN KEY (invoice_id) REFERENCES public.invoices(id);


--
-- Name: payment_reports payment_reports_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_reports
    ADD CONSTRAINT payment_reports_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: payment_transactions payment_transactions_invoice_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.payment_transactions
    ADD CONSTRAINT payment_transactions_invoice_id_fkey FOREIGN KEY (invoice_id) REFERENCES public.invoices(id);


--
-- Name: privacy_notice_reads privacy_notice_reads_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.privacy_notice_reads
    ADD CONSTRAINT privacy_notice_reads_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id) ON DELETE CASCADE;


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
-- Name: room_asset_events room_asset_events_actor_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_asset_events
    ADD CONSTRAINT room_asset_events_actor_id_fkey FOREIGN KEY (actor_id) REFERENCES public.users(id);


--
-- Name: room_asset_events room_asset_events_asset_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_asset_events
    ADD CONSTRAINT room_asset_events_asset_id_fkey FOREIGN KEY (asset_id) REFERENCES public.room_assets(id) ON DELETE CASCADE;


--
-- Name: room_assets room_assets_bed_space_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_assets
    ADD CONSTRAINT room_assets_bed_space_id_fkey FOREIGN KEY (bed_space_id) REFERENCES public.bed_spaces(id) ON DELETE CASCADE;


--
-- Name: room_assets room_assets_item_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_assets
    ADD CONSTRAINT room_assets_item_id_fkey FOREIGN KEY (item_id) REFERENCES public.inspection_items(id);


--
-- Name: room_assets room_assets_room_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_assets
    ADD CONSTRAINT room_assets_room_id_fkey FOREIGN KEY (room_id) REFERENCES public.rooms(id) ON DELETE CASCADE;


--
-- Name: room_change_requests room_change_requests_bed_space_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_change_requests
    ADD CONSTRAINT room_change_requests_bed_space_id_fkey FOREIGN KEY (bed_space_id) REFERENCES public.bed_spaces(id);


--
-- Name: room_change_requests room_change_requests_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_change_requests
    ADD CONSTRAINT room_change_requests_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: room_change_requests room_change_requests_decided_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_change_requests
    ADD CONSTRAINT room_change_requests_decided_by_fkey FOREIGN KEY (decided_by) REFERENCES public.users(id);


--
-- Name: room_change_requests room_change_requests_new_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_change_requests
    ADD CONSTRAINT room_change_requests_new_booking_id_fkey FOREIGN KEY (new_booking_id) REFERENCES public.bookings(id);


--
-- Name: room_change_requests room_change_requests_partner_bed_space_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_change_requests
    ADD CONSTRAINT room_change_requests_partner_bed_space_id_fkey FOREIGN KEY (partner_bed_space_id) REFERENCES public.bed_spaces(id);


--
-- Name: room_change_requests room_change_requests_partner_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_change_requests
    ADD CONSTRAINT room_change_requests_partner_booking_id_fkey FOREIGN KEY (partner_booking_id) REFERENCES public.bookings(id);


--
-- Name: room_change_requests room_change_requests_partner_new_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_change_requests
    ADD CONSTRAINT room_change_requests_partner_new_booking_id_fkey FOREIGN KEY (partner_new_booking_id) REFERENCES public.bookings(id);


--
-- Name: room_change_requests room_change_requests_partner_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_change_requests
    ADD CONSTRAINT room_change_requests_partner_student_id_fkey FOREIGN KEY (partner_student_id) REFERENCES public.students(id);


--
-- Name: room_change_requests room_change_requests_student_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_change_requests
    ADD CONSTRAINT room_change_requests_student_id_fkey FOREIGN KEY (student_id) REFERENCES public.students(id);


--
-- Name: room_change_requests room_change_requests_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_change_requests
    ADD CONSTRAINT room_change_requests_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.academic_terms(id);


--
-- Name: room_change_requests room_change_requests_wanted_room_type_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_change_requests
    ADD CONSTRAINT room_change_requests_wanted_room_type_id_fkey FOREIGN KEY (wanted_room_type_id) REFERENCES public.room_types(id);


--
-- Name: room_type_items room_type_items_item_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_type_items
    ADD CONSTRAINT room_type_items_item_id_fkey FOREIGN KEY (item_id) REFERENCES public.inspection_items(id) ON DELETE CASCADE;


--
-- Name: room_type_items room_type_items_room_type_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.room_type_items
    ADD CONSTRAINT room_type_items_room_type_id_fkey FOREIGN KEY (room_type_id) REFERENCES public.room_types(id) ON DELETE CASCADE;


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
-- Name: staff_buildings staff_buildings_building_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_buildings
    ADD CONSTRAINT staff_buildings_building_id_fkey FOREIGN KEY (building_id) REFERENCES public.buildings(id) ON DELETE CASCADE;


--
-- Name: staff_buildings staff_buildings_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_buildings
    ADD CONSTRAINT staff_buildings_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id);


--
-- Name: staff_schedules staff_schedules_user_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_schedules
    ADD CONSTRAINT staff_schedules_user_id_fkey FOREIGN KEY (user_id) REFERENCES public.users(id);


--
-- Name: staff_shifts staff_shifts_schedule_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.staff_shifts
    ADD CONSTRAINT staff_shifts_schedule_id_fkey FOREIGN KEY (schedule_id) REFERENCES public.staff_schedules(id) ON DELETE CASCADE;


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
-- Name: term_beds term_beds_room_type_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_beds
    ADD CONSTRAINT term_beds_room_type_id_fkey FOREIGN KEY (room_type_id) REFERENCES public.room_types(id);


--
-- Name: term_beds term_beds_term_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.term_beds
    ADD CONSTRAINT term_beds_term_id_fkey FOREIGN KEY (term_id) REFERENCES public.academic_terms(id) ON DELETE CASCADE;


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
-- Name: terminations terminations_booking_id_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.terminations
    ADD CONSTRAINT terminations_booking_id_fkey FOREIGN KEY (booking_id) REFERENCES public.bookings(id);


--
-- Name: terminations terminations_cancelled_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.terminations
    ADD CONSTRAINT terminations_cancelled_by_fkey FOREIGN KEY (cancelled_by) REFERENCES public.users(id);


--
-- Name: terminations terminations_created_by_fkey; Type: FK CONSTRAINT; Schema: public; Owner: -
--

ALTER TABLE ONLY public.terminations
    ADD CONSTRAINT terminations_created_by_fkey FOREIGN KEY (created_by) REFERENCES public.users(id);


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

\unrestrict iA5N9ueRhwNejNZn4qgNvaOiDMfSxvPL6KDldCekjfaKYQppZXqnL9bJyP4PeDa


-- =============================================================================
-- EcoDot Music App — Supabase Schema Blueprint (Privacy-First + Email 2FA + Admin)
-- Paste into Supabase SQL Editor when you connect your Supabase project.
-- =============================================================================

-- 1. Minimal User Profiles (no contacts, no GPS, no call logs, no device IDs)
create table if not exists public.user_profiles (
    id uuid primary key references auth.users(id) on delete cascade,
    email text,
    display_name text not null default 'EcoDot Listener',
    avatar_url text,
    country_code text not null default 'ZZ',
    favorite_genres text[] not null default '{}',
    role text not null default 'user' check (role in ('user', 'admin')),
    is_guest boolean not null default false,
    two_factor_email_enabled boolean not null default true,
    privacy_consent_at timestamptz,
    created_at timestamptz not null default now(),
    last_seen_at timestamptz not null default now()
);

-- 2. Trusted Devices (tracks safe model labels only — triggers 6-digit Email OTP on new devices)
create table if not exists public.trusted_devices (
    id uuid primary key default gen_random_uuid(),
    user_id uuid not null references public.user_profiles(id) on delete cascade,
    device_token_hash text not null, -- SHA-256 hash of random app-generated install UUID (never IMEI/serial)
    device_label text not null,      -- e.g. "Vivo V2334" or "Pixel 9"
    verified_at timestamptz not null default now(),
    last_active_at timestamptz not null default now(),
    revoked boolean not null default false,
    unique (user_id, device_token_hash)
);

-- 3. Cloud Sync & Backup Snapshots (unlocked for Google accounts; blocked for Guests)
create table if not exists public.user_library_backups (
    user_id uuid primary key references public.user_profiles(id) on delete cascade,
    schema_version int not null default 1,
    backup_json jsonb not null default '{}'::jsonb,
    updated_at timestamptz not null default now()
);

-- 4. Dynamic Global / Country Festival Events (admin pushes live without updating APK)
create table if not exists public.festival_events (
    id text primary key,
    title text not null,
    subtitle text not null,
    badge text not null default 'Global Event',
    search_query text not null,
    country_codes text[] not null default '{}', -- empty = global
    start_date date not null,
    end_date date not null,
    accent_hex text not null default '#FFFFFF',
    is_festival boolean not null default true,
    active boolean not null default true,
    created_at timestamptz not null default now()
);

-- 5. Security & Anti-Bot Audit Log (Play Integrity / Turnstile / OTP failures — Admin visible)
create table if not exists public.security_audit_logs (
    id bigint generated always as identity primary key,
    user_id uuid references public.user_profiles(id) on delete set null,
    event_type text not null, -- 'bot_blocked', 'otp_sent', 'otp_failed', 'new_device_verified', 'account_deleted'
    country_code text,
    metadata jsonb not null default '{}'::jsonb,
    created_at timestamptz not null default now()
);

-- 6. Row Level Security (strict isolation: users only see their own rows; admins see overview)
alter table public.user_profiles enable row level security;
alter table public.trusted_devices enable row level security;
alter table public.user_library_backups enable row level security;
alter table public.festival_events enable row level security;
alter table public.security_audit_logs enable row level security;

create or replace function public.is_admin()
returns boolean language sql security definer stable as $$
    select exists (
        select 1 from public.user_profiles
        where id = auth.uid() and role = 'admin'
    );
$$;

-- Profiles
create policy "Users read own profile" on public.user_profiles
    for select using (auth.uid() = id or public.is_admin());
create policy "Users update own profile" on public.user_profiles
    for update using (auth.uid() = id)
    with check (auth.uid() = id and role = (select role from public.user_profiles where id = auth.uid()));
create policy "Users insert own profile" on public.user_profiles
    for insert with check (auth.uid() = id and role = 'user');

-- Trusted devices
create policy "Users manage own devices" on public.trusted_devices
    for all using (auth.uid() = user_id or public.is_admin())
    with check (auth.uid() = user_id);

-- Backups (Google-authenticated non-guest users only)
create policy "Verified non-guest users manage own backup" on public.user_library_backups
    for all using (
        auth.uid() = user_id
        and exists (select 1 from public.user_profiles p where p.id = auth.uid() and not p.is_guest)
    )
    with check (
        auth.uid() = user_id
        and exists (select 1 from public.user_profiles p where p.id = auth.uid() and not p.is_guest)
    );

-- Festival events: everyone can read active events, only admin can write
create policy "Anyone reads active festival events" on public.festival_events
    for select using (active = true or public.is_admin());
create policy "Admins manage festival events" on public.festival_events
    for all using (public.is_admin()) with check (public.is_admin());

-- Security logs: admin only read, service role writes via Edge Functions
create policy "Admins read security logs" on public.security_audit_logs
    for select using (public.is_admin());

-- 7. Admin Dashboard Summary View (run as admin in Supabase Studio or private web admin)
create or replace view public.admin_dashboard_summary as
select
    (select count(*) from public.user_profiles) as total_users,
    (select count(*) from public.user_profiles where is_guest = false) as google_users,
    (select count(*) from public.user_profiles where is_guest = true) as guest_users,
    (select count(*) from public.user_profiles where last_seen_at >= now() - interval '24 hours') as dau_24h,
    (select count(*) from public.user_profiles where last_seen_at >= now() - interval '7 days') as wau_7d,
    (select count(*) from public.festival_events where active = true and current_date between start_date and end_date) as active_festivals_today,
    (select count(*) from public.security_audit_logs where event_type = 'bot_blocked' and created_at >= now() - interval '24 hours') as bots_blocked_24h;

-- Example festival seed rows
insert into public.festival_events (id, title, subtitle, badge, search_query, country_codes, start_date, end_date, accent_hex, is_festival)
values
    ('christmas_2026', 'Christmas & Holiday Glow', 'Cozy winter classics, acoustic carols & fireside warmth', 'Global Festival', 'cozy christmas holiday classics acoustic', '{}', '2026-12-18', '2026-12-26', '#EF5350', true),
    ('new_year_2027', 'New Year''s Countdown', 'Party anthems, biggest hits of the year & midnight energy', 'Global Event', 'new year party countdown hits', '{}', '2026-12-29', '2027-01-03', '#FFD54F', true),
    ('diwali_2026', 'Diwali — Festival of Lights', 'Festive classics, warm indie-bollywood & celebration mixes', 'India Festival', 'diwali festive bollywood playlist', '{"IN","SG","MY","GB","US","CA"}', '2026-11-05', '2026-11-11', '#FFB74D', true)
on conflict (id) do nothing;

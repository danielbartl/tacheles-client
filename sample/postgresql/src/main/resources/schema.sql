create table if not exists invoice (
    number text primary key,
    customer text not null,
    approved boolean not null
);

create table if not exists tacheles_events (
    source text not null,
    event_id text not null,
    event_type text not null,
    happened_at timestamptz not null,
    customer_id text,
    user_id text,
    application_version text,
    primary key (source, event_id)
);

create index if not exists tacheles_events_time on tacheles_events (happened_at);

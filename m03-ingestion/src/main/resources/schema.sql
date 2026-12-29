create table if not exists ingested_source (
    source     text primary key,
    hash       text not null,
    chunks     int not null,
    updated_at timestamptz not null default now()
);

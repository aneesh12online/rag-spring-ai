create table if not exists rag_trace (
    id         bigint generated always as identity primary key,
    created_at timestamptz not null default now(),
    username   text not null,
    question   text not null,
    answer     text not null,
    outcome    text not null,
    chunks     text not null,
    helpful    boolean
);

create table if not exists article_state (
    article_id  text primary key,
    fingerprint int not null
);

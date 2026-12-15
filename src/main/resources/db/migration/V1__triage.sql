-- One row per distinct input and triager: the same build sent twice is answered from here, unpaid.
create table triage (
    id             uuid primary key,
    input_hash     text        not null unique,
    created_at     timestamptz not null default now(),
    triaged_by     text        not null,
    commit_message text        not null,
    diff           text        not null,
    model_calls    integer     not null,
    input_tokens   bigint      not null,
    output_tokens  bigint      not null,
    fallbacks      integer     not null
);

create table failure_group (
    id           bigint generated always as identity primary key,
    triage_id    uuid    not null references triage on delete cascade,
    position     integer not null,
    category     text    not null
        check (category in ('PRODUCT_BUG', 'TEST_BUG', 'ENVIRONMENT', 'FLAKY')),
    suspect_file text,
    explanation  text    not null,
    unique (triage_id, position)
);

create table failure (
    group_id bigint  not null references failure_group on delete cascade,
    position integer not null,
    test     text    not null,
    flaky    boolean not null,
    type     text    not null,
    message  text    not null,
    trace    text    not null,
    primary key (group_id, position)
);

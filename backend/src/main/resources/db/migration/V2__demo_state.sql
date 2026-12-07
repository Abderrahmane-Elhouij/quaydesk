-- When the demo data was last generated (one row at most). Lets a public demo that wakes up
-- several times a day keep its data, and regenerate it only once it gets old.
create table demo_state (
    id        smallint primary key default 1 check (id = 1),
    seeded_at timestamptz not null
);

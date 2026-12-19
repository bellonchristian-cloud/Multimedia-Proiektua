-- Blog social: respuestas a publicaciones y respuestas anidadas (@menciones se resuelven en la app).
-- Ejecutar después de 20261219010000_feed.sql.

create table if not exists public.post_replies (
    id uuid primary key default gen_random_uuid(),
    post_id uuid not null references public.posts (id) on delete cascade,
    author_id uuid not null references public.profiles (id) on delete cascade,
    parent_reply_id uuid references public.post_replies (id) on delete cascade,
    body text not null,
    created_at timestamptz not null default now(),
    constraint post_replies_body_length check (char_length(body) between 1 and 1000)
);

create index if not exists post_replies_post_created_idx on public.post_replies (post_id, created_at asc);
create index if not exists post_replies_author_idx on public.post_replies (author_id);

alter table public.post_replies enable row level security;

drop policy if exists "post_replies_select_authenticated" on public.post_replies;
create policy "post_replies_select_authenticated"
    on public.post_replies for select
    to authenticated
    using (true);

drop policy if exists "post_replies_insert_own" on public.post_replies;
create policy "post_replies_insert_own"
    on public.post_replies for insert
    to authenticated
    with check (author_id = auth.uid());

drop policy if exists "post_replies_delete_own" on public.post_replies;
create policy "post_replies_delete_own"
    on public.post_replies for delete
    to authenticated
    using (author_id = auth.uid());

-- Blog/feed social: estadísticas públicas, publicaciones y fotos WebP ligeras.
-- Ejecutar después de 20261219000000_social.sql.

alter table public.profiles
    add column if not exists stats jsonb;

create table if not exists public.posts (
    id uuid primary key default gen_random_uuid(),
    author_id uuid not null references public.profiles (id) on delete cascade,
    kind text not null check (kind in ('STATUS', 'PR', 'ROUTINE', 'PHOTO', 'STATS')),
    title text,
    body text not null default '',
    payload jsonb not null default '{}'::jsonb,
    image_path text,
    created_at timestamptz not null default now(),
    constraint posts_title_length check (title is null or char_length(title) <= 120),
    constraint posts_body_length check (char_length(body) <= 2000)
);

create index if not exists posts_created_at_idx on public.posts (created_at desc);
create index if not exists posts_author_idx on public.posts (author_id);

alter table public.posts enable row level security;

drop policy if exists "posts_select_authenticated" on public.posts;
create policy "posts_select_authenticated"
    on public.posts for select
    to authenticated
    using (true);

drop policy if exists "posts_insert_own" on public.posts;
create policy "posts_insert_own"
    on public.posts for insert
    to authenticated
    with check (author_id = auth.uid());

drop policy if exists "posts_update_own" on public.posts;
create policy "posts_update_own"
    on public.posts for update
    to authenticated
    using (author_id = auth.uid())
    with check (author_id = auth.uid());

drop policy if exists "posts_delete_own" on public.posts;
create policy "posts_delete_own"
    on public.posts for delete
    to authenticated
    using (author_id = auth.uid());

-- Bucket de fotos de publicaciones: 720p WebP, máximo 1 MB, solo en la carpeta del autor.
insert into storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
values ('post_images', 'post_images', true, 1048576, array['image/webp'])
on conflict (id) do update
set public = excluded.public,
    file_size_limit = excluded.file_size_limit,
    allowed_mime_types = excluded.allowed_mime_types;

drop policy if exists "post_images_public_read" on storage.objects;
create policy "post_images_public_read"
    on storage.objects for select
    using (bucket_id = 'post_images');

drop policy if exists "post_images_insert_own" on storage.objects;
create policy "post_images_insert_own"
    on storage.objects for insert
    to authenticated
    with check (
        bucket_id = 'post_images'
        and (storage.foldername(name))[1] = auth.uid()::text
        and lower(storage.extension(name)) = 'webp'
    );

drop policy if exists "post_images_update_own" on storage.objects;
create policy "post_images_update_own"
    on storage.objects for update
    to authenticated
    using (
        bucket_id = 'post_images'
        and (storage.foldername(name))[1] = auth.uid()::text
    )
    with check (
        bucket_id = 'post_images'
        and (storage.foldername(name))[1] = auth.uid()::text
        and lower(storage.extension(name)) = 'webp'
    );

drop policy if exists "post_images_delete_own" on storage.objects;
create policy "post_images_delete_own"
    on storage.objects for delete
    to authenticated
    using (
        bucket_id = 'post_images'
        and (storage.foldername(name))[1] = auth.uid()::text
    );

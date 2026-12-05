-- Run once against an existing LikeStorm database to enable profile editing.
ALTER TABLE user
    ADD COLUMN avatar TEXT NULL,
    ADD COLUMN bio VARCHAR(80) NOT NULL DEFAULT '';

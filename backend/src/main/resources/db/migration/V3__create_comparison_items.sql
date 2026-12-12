CREATE TABLE comparison_items (
    user_id BIGINT NOT NULL,
    cafe_id BIGINT NOT NULL,
    position SMALLINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT pk_comparison_items
        PRIMARY KEY (user_id, cafe_id),

    CONSTRAINT uq_comparison_items_user_position
        UNIQUE (user_id, position),

    CONSTRAINT chk_comparison_items_position
        CHECK (position BETWEEN 1 AND 3),

    CONSTRAINT fk_comparison_items_user
        FOREIGN KEY (user_id)
        REFERENCES users(user_id)
        ON DELETE CASCADE,

    CONSTRAINT fk_comparison_items_cafe
        FOREIGN KEY (cafe_id)
        REFERENCES cafes(cafe_id)
        ON DELETE CASCADE
);

CREATE INDEX idx_comparison_items_cafe_id
    ON comparison_items (cafe_id);

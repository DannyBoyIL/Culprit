CREATE TABLE IF NOT EXISTS orders (
  id          BIGSERIAL PRIMARY KEY,
  customer_id TEXT NOT NULL,
  region      TEXT NOT NULL,
  placed_on   DATE NOT NULL,
  coupon      TEXT,
  status      TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS order_items (
  order_id   BIGINT NOT NULL REFERENCES orders (id),
  sku        TEXT NOT NULL,
  unit_price NUMERIC(12, 2) NOT NULL,
  quantity   INT NOT NULL
);

-- Payment gateway schema migration (idempotent).
--
-- Applied automatically at startup (spring.sql.init, statement separator ";;") BEFORE Hibernate validates the
-- schema, so an existing bookworm_db created for the old payments model is upgraded in place. Every statement
-- is safe to run repeatedly and on an already-migrated database.
--
-- To apply it by hand instead:  psql -1 -h localhost -p 5433 -U postgres -d bookworm_db -f payment-gateway-migration.sql
-- (-1 = single transaction; psql prompts for the password, never put it on the command line).

-- ---------------------------------------------------------------- orders.payment_status
ALTER TABLE orders ADD COLUMN IF NOT EXISTS payment_status VARCHAR(20);;
UPDATE orders SET payment_status = 'PENDING' WHERE payment_status IS NULL;;
ALTER TABLE orders ALTER COLUMN payment_status SET DEFAULT 'PENDING';;
ALTER TABLE orders ALTER COLUMN payment_status SET NOT NULL;;
ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_payment_status_check;;
ALTER TABLE orders ADD CONSTRAINT orders_payment_status_check CHECK (payment_status IN ('PENDING', 'PAID', 'REFUNDED'));;

-- ---------------------------------------------------------------- payments: old columns -> new columns
-- payable_amount -> amount, transaction_ref -> transaction_id, paid_at -> created_at.
-- If Hibernate (ddl-auto=update) already created the new column, keep its data, fill the gaps and drop the old one.
DO $$
DECLARE
    pair text[];
    old_col text;
    new_col text;
BEGIN
    FOREACH pair SLICE 1 IN ARRAY ARRAY[
            ['payable_amount', 'amount'], ['transaction_ref', 'transaction_id'], ['paid_at', 'created_at']] LOOP
        old_col := pair[1];
        new_col := pair[2];
        IF EXISTS (SELECT 1 FROM information_schema.columns
                   WHERE table_schema = current_schema() AND table_name = 'payments' AND column_name = old_col) THEN
            IF EXISTS (SELECT 1 FROM information_schema.columns
                       WHERE table_schema = current_schema() AND table_name = 'payments' AND column_name = new_col) THEN
                EXECUTE format('UPDATE payments SET %I = %I WHERE %I IS NULL', new_col, old_col, new_col);
                EXECUTE format('ALTER TABLE payments DROP COLUMN %I', old_col);
            ELSE
                EXECUTE format('ALTER TABLE payments RENAME COLUMN %I TO %I', old_col, new_col);
            END IF;
        END IF;
    END LOOP;
END $$;;

ALTER TABLE payments ADD COLUMN IF NOT EXISTS currency VARCHAR(3);;
UPDATE payments SET currency = 'INR' WHERE currency IS NULL;;
ALTER TABLE payments ALTER COLUMN currency SET DEFAULT 'INR';;
ALTER TABLE payments ALTER COLUMN currency SET NOT NULL;;
ALTER TABLE payments ALTER COLUMN amount SET NOT NULL;;
ALTER TABLE payments ALTER COLUMN status SET DEFAULT 'INITIATED';;
ALTER TABLE payments ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;;

-- ---------------------------------------------------------------- payments: CHECK constraints
-- Drop whatever CHECKs guard payment_method / status (their names differ between databases), map the old
-- values to the new ones, then add the new CHECKs.
DO $$
DECLARE
    c record;
BEGIN
    FOR c IN SELECT conname FROM pg_constraint
             WHERE conrelid = 'payments'::regclass AND contype = 'c'
               AND (pg_get_constraintdef(oid) LIKE '%payment_method%' OR pg_get_constraintdef(oid) LIKE '%status%') LOOP
        EXECUTE format('ALTER TABLE payments DROP CONSTRAINT %I', c.conname);
    END LOOP;
END $$;;

UPDATE payments SET payment_method = 'CARD' WHERE payment_method IN ('CREDIT_CARD', 'DEBIT_CARD');;
UPDATE payments SET payment_method = 'NET_BANKING' WHERE payment_method = 'WALLET';;
ALTER TABLE payments ADD CONSTRAINT payments_payment_method_check CHECK (payment_method IN ('CARD', 'UPI', 'NET_BANKING', 'COD'));;
ALTER TABLE payments ADD CONSTRAINT payments_status_check CHECK (status IN ('INITIATED', 'SUCCESS', 'FAILED', 'REFUNDED'));;

-- ---------------------------------------------------------------- backfill orders from existing payments
UPDATE orders o SET payment_status = 'PAID'
    WHERE o.payment_status = 'PENDING'
      AND EXISTS (SELECT 1 FROM payments p WHERE p.order_id = o.id AND p.status = 'SUCCESS');;
UPDATE orders o SET payment_status = 'REFUNDED'
    WHERE o.payment_status = 'PENDING'
      AND EXISTS (SELECT 1 FROM payments p WHERE p.order_id = o.id AND p.status = 'REFUNDED');;

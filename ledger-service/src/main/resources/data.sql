-- Pre-populate default accounts for SwiftPay Ledger Service
INSERT INTO accounts (id, balance, currency) VALUES ('user1', 10000000.00, 'USD') ON CONFLICT (id) DO UPDATE SET balance = 10000000.00;
INSERT INTO accounts (id, balance, currency) VALUES ('user2', 500.00, 'USD') ON CONFLICT (id) DO UPDATE SET balance = 500.00;
INSERT INTO accounts (id, balance, currency) VALUES ('user3', 100.00, 'USD') ON CONFLICT (id) DO UPDATE SET balance = 100.00;
INSERT INTO accounts (id, balance, currency) VALUES ('user4', 0.00, 'USD') ON CONFLICT (id) DO UPDATE SET balance = 0.00;

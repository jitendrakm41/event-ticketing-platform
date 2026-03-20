-- =============================================
-- Seed Data for Event Ticketing Platform (PostgreSQL)
-- =============================================

-- =====================
-- USERS
-- =====================
INSERT INTO users (name, email, phone, password_hash, role, active, created_at) VALUES
('Jitendra Kumar Mishra', 'jitendra@ticketing.com', '9876543210', 'admin123', 'ADMIN', TRUE, NOW()),
('BCCI Events', 'bcci@events.com', '9876543211', 'org123', 'ORGANIZER', TRUE, NOW()),
('BookMyShow', 'ops@bookmyshow.com', '9876543212', 'org123', 'ORGANIZER', TRUE, NOW()),
('Rahul Sharma', 'rahul@gmail.com', '9876543213', 'cust123', 'CUSTOMER', TRUE, NOW()),
('Priya Patel', 'priya@gmail.com', '9876543214', 'cust123', 'CUSTOMER', TRUE, NOW());

-- =====================
-- VENUES
-- =====================
INSERT INTO venues (name, city, address, capacity) VALUES
('M. Chinnaswamy Stadium', 'Bangalore', 'MG Road, Bangalore 560001', 40000),
('MA Chidambaram Stadium', 'Chennai', 'Chepauk, Chennai 600005', 50000),
('Jio World Garden', 'Mumbai', 'BKC, Mumbai 400051', 15000),
('HICC', 'Hyderabad', 'Madhapur, Hyderabad 500081', 6000);

-- =====================
-- EVENTS
-- =====================
INSERT INTO events (name, description, category, event_date, status, venue_id, organizer_id, created_at) VALUES
('RCB vs MI - IPL 2026', 'High voltage IPL match at Chinnaswamy Stadium', 'Sports', '2026-04-10 18:30:00', 'PUBLISHED', 1, 2, NOW()),
('CSK vs KKR - IPL 2026', 'Exciting IPL match at Chepauk', 'Sports', '2026-04-15 19:30:00', 'PUBLISHED', 2, 2, NOW()),
('Arijit Singh Live', 'Arijit Singh live concert tour 2026', 'Music', '2026-05-20 19:00:00', 'PUBLISHED', 3, 3, NOW()),
('Tech Summit 2026', 'India largest tech conference', 'Conference', '2026-06-01 09:00:00', 'DRAFT', 4, 3, NOW());

-- =====================
-- PRICING TIERS
-- =====================
INSERT INTO pricing_tiers (event_id, name, base_price) VALUES
(1, 'VIP Front', 15000.00),
(1, 'VIP Rear', 12000.00),
(1, 'Premium Front', 6000.00),
(1, 'Premium Rear', 5000.00),
(1, 'Gallery', 1500.00);

-- =====================
-- SEATS
-- =====================

-- VIP Front
INSERT INTO seats (event_id, tier_id, seat_row, seat_number, seat_type, status) VALUES
(1, 1, 'A', 'A1', 'STANDARD', 'AVAILABLE'),
(1, 1, 'A', 'A2', 'STANDARD', 'AVAILABLE'),
(1, 1, 'A', 'A3', 'STANDARD', 'AVAILABLE'),
(1, 1, 'A', 'A4', 'STANDARD', 'AVAILABLE'),
(1, 1, 'A', 'A5', 'STANDARD', 'AVAILABLE');

-- VIP Rear
INSERT INTO seats (event_id, tier_id, seat_row, seat_number, seat_type, status) VALUES
(1, 2, 'B', 'B1', 'STANDARD', 'AVAILABLE'),
(1, 2, 'B', 'B2', 'STANDARD', 'AVAILABLE'),
(1, 2, 'B', 'B3', 'STANDARD', 'AVAILABLE'),
(1, 2, 'B', 'B4', 'STANDARD', 'AVAILABLE'),
(1, 2, 'B', 'B5', 'STANDARD', 'AVAILABLE');

-- Premium Front
INSERT INTO seats (event_id, tier_id, seat_row, seat_number, seat_type, status) VALUES
(1, 3, 'C', 'C1', 'STANDARD', 'AVAILABLE'),
(1, 3, 'C', 'C2', 'STANDARD', 'AVAILABLE'),
(1, 3, 'C', 'C3', 'STANDARD', 'AVAILABLE'),
(1, 3, 'C', 'C4', 'STANDARD', 'AVAILABLE'),
(1, 3, 'C', 'C5', 'STANDARD', 'AVAILABLE');

-- Premium Rear
INSERT INTO seats (event_id, tier_id, seat_row, seat_number, seat_type, status) VALUES
(1, 4, 'D', 'D1', 'STANDARD', 'AVAILABLE'),
(1, 4, 'D', 'D2', 'STANDARD', 'AVAILABLE'),
(1, 4, 'D', 'D3', 'STANDARD', 'AVAILABLE'),
(1, 4, 'D', 'D4', 'STANDARD', 'AVAILABLE'),
(1, 4, 'D', 'D5', 'STANDARD', 'AVAILABLE');

-- Gallery
INSERT INTO seats (event_id, tier_id, seat_row, seat_number, seat_type, status) VALUES
(1, 5, 'E', 'E1', 'STANDARD', 'AVAILABLE'),
(1, 5, 'E', 'E2', 'STANDARD', 'AVAILABLE'),
(1, 5, 'E', 'E3', 'STANDARD', 'AVAILABLE'),
(1, 5, 'E', 'E4', 'STANDARD', 'AVAILABLE'),
(1, 5, 'E', 'E5', 'STANDARD', 'AVAILABLE'),
(1, 5, 'F', 'F1', 'STANDARD', 'AVAILABLE'),
(1, 5, 'F', 'F2', 'STANDARD', 'AVAILABLE'),
(1, 5, 'F', 'F3', 'STANDARD', 'AVAILABLE'),
(1, 5, 'F', 'F4', 'STANDARD', 'AVAILABLE'),
(1, 5, 'F', 'F5', 'STANDARD', 'AVAILABLE');

-- =====================
-- OFFERS
-- =====================
INSERT INTO offers (code, description, discount_type, discount_value, max_usage, current_usage, valid_from, valid_to, event_id) VALUES
('IPL10', 'IPL early bird 10% off', 'PERCENTAGE', 10.00, 500, 0, '2026-03-01 00:00:00', '2026-04-09 23:59:59', 1),
('FLAT500', 'Flat Rs 500 off', 'FLAT', 500.00, 100, 0, '2026-03-01 00:00:00', '2026-03-31 23:59:59', 1);
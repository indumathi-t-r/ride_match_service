-- Seed data for ridematch database
-- Runs on application startup (spring.sql.init.mode=always)
-- JPA ddl-auto=update creates the tables; this file inserts rows only if empty.

INSERT INTO riders (name, phone)
SELECT 'Alice Johnson', '+1-555-0101'
WHERE NOT EXISTS (SELECT 1 FROM riders WHERE phone = '+1-555-0101');

INSERT INTO riders (name, phone)
SELECT 'Bob Smith', '+1-555-0102'
WHERE NOT EXISTS (SELECT 1 FROM riders WHERE phone = '+1-555-0102');

INSERT INTO riders (name, phone)
SELECT 'Carol Williams', '+1-555-0103'
WHERE NOT EXISTS (SELECT 1 FROM riders WHERE phone = '+1-555-0103');

INSERT INTO riders (name, phone)
SELECT 'David Brown', '+1-555-0104'
WHERE NOT EXISTS (SELECT 1 FROM riders WHERE phone = '+1-555-0104');

INSERT INTO riders (name, phone)
SELECT 'Eva Martinez', '+1-555-0105'
WHERE NOT EXISTS (SELECT 1 FROM riders WHERE phone = '+1-555-0105');

-- Drivers seeded around San Francisco downtown (37.77, -122.41)
INSERT INTO drivers (name, phone, vehicle_number, latitude, longitude, status, last_updated)
SELECT 'Tom Harris', '+1-555-0201', 'CA-D001', 37.7749, -122.4194, 'AVAILABLE', NOW()
WHERE NOT EXISTS (SELECT 1 FROM drivers WHERE phone = '+1-555-0201');

INSERT INTO drivers (name, phone, vehicle_number, latitude, longitude, status, last_updated)
SELECT 'Sara Lee', '+1-555-0202', 'CA-D002', 37.7800, -122.4150, 'AVAILABLE', NOW()
WHERE NOT EXISTS (SELECT 1 FROM drivers WHERE phone = '+1-555-0202');

INSERT INTO drivers (name, phone, vehicle_number, latitude, longitude, status, last_updated)
SELECT 'Mike Chen', '+1-555-0203', 'CA-D003', 37.7720, -122.4230, 'AVAILABLE', NOW()
WHERE NOT EXISTS (SELECT 1 FROM drivers WHERE phone = '+1-555-0203');

INSERT INTO drivers (name, phone, vehicle_number, latitude, longitude, status, last_updated)
SELECT 'Priya Patel', '+1-555-0204', 'CA-D004', 37.7850, -122.4100, 'AVAILABLE', NOW()
WHERE NOT EXISTS (SELECT 1 FROM drivers WHERE phone = '+1-555-0204');

INSERT INTO drivers (name, phone, vehicle_number, latitude, longitude, status, last_updated)
SELECT 'Jake Wilson', '+1-555-0205', 'CA-D005', 37.7700, -122.4180, 'AVAILABLE', NOW()
WHERE NOT EXISTS (SELECT 1 FROM drivers WHERE phone = '+1-555-0205');

INSERT INTO drivers (name, phone, vehicle_number, latitude, longitude, status, last_updated)
SELECT 'Lily Zhang', '+1-555-0206', 'CA-D006', 37.7760, -122.4260, 'OFFLINE', NOW()
WHERE NOT EXISTS (SELECT 1 FROM drivers WHERE phone = '+1-555-0206');

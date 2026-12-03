-- seed.sql: demo data so you can try the app straight away (run after schema.sql).
-- Demo logins (CHANGE THEM before a real event):
--   admin@kiosk.test / Admin@Kiosk2026     staff@kiosk.test / Staff@Kiosk2026     tunde@kiosk.test / Staff@Kiosk2026
-- Guest invite codes: Ada RVPB-XQMT, Emeka DSJE-8WM4, Funmi W4CP-WQZZ, Chidi R7H2-DJHE, Zainab 7FRP-HXRQ

INSERT INTO events (id, name, venue, event_date) VALUES                          -- add three events
 (1, 'Johnson Wedding',  'Eko Hotel, Victoria Island', '2026-12-12'),            -- event 1
 (2, 'Okafor 50th Birthday', 'Transcorp Hilton, Abuja', '2026-12-19'),           -- event 2
 (3, 'Corporate Dinner', 'Hotel Presidential, Port Harcourt', '2027-01-09');     -- event 3

INSERT INTO guests (event_id, name, table_no, seat_no, invite_code) VALUES       -- add five guests with random codes
 (1, 'Ada Johnson',    4, 3, 'RVPB-XQMT'),                                       -- Ada: Johnson Wedding, table 4 seat 3
 (1, 'Emeka Obi',      4, 4, 'DSJE-8WM4'),                                       -- Emeka: same table, next seat
 (1, 'Funmi Adeyemi',  2, 1, 'W4CP-WQZZ'),                                       -- Funmi: table 2 seat 1
 (1, 'Chidi Nwosu',    7, 5, 'R7H2-DJHE'),                                       -- Chidi: table 7 seat 5
 (2, 'Zainab Bello',   1, 2, '7FRP-HXRQ');                                       -- Zainab: the birthday, table 1 seat 2

INSERT INTO menu_items (event_id, name, description, category, available) VALUES -- add the menus
 (1, 'Jollof Rice',           'Smoky party jollof with plantain', 'food', 1),    -- available
 (1, 'Fried Rice & Chicken',  'With coleslaw on the side',        'food', 1),    -- available
 (1, 'Small Chops',           'Puff-puff, samosa, spring rolls',  'small_chops', 1), -- available (v1.3: Small chops section)
 (1, 'Chapman',               'Chilled, with a slice of cucumber','soft_drink', 1), -- available (v1.3: Soft drinks section)
 (1, 'Bottled Water',         '75cl, cold',                       'soft_drink', 0), -- UNAVAILABLE on purpose, to show the greyed-out look
 (2, 'Pounded Yam & Egusi',   'With assorted meat',               'food', 1),    -- birthday menu
 (2, 'Zobo',                  'Chilled hibiscus drink',           'soft_drink', 1); -- birthday menu (v1.3: Soft drinks section)

INSERT INTO staff (name, email, password_hash, role, is_owner) VALUES            -- add staff; only bcrypt hashes (cost 12) are stored, never passwords
 ('Mrs. Bisi (Admin)', 'admin@kiosk.test', '$2b$12$fdVsW7/XB9DIQZ4M3zbYeuGgXAuyrBsBrbMFJELOf7u8CAvbDWIrO', 'admin', 1), -- the main admin (owner): approves sign-ups
 ('Kemi Okon',         'staff@kiosk.test', '$2b$12$YmqbVY/DgBaONsDT9RARmud9FEhwZ.jqaDOoIao6XkWBezcIxF.pm', 'staff', 0), -- catering staff
 ('Tunde Bakare',      'tunde@kiosk.test', '$2b$12$YmqbVY/DgBaONsDT9RARmud9FEhwZ.jqaDOoIao6XkWBezcIxF.pm', 'staff', 0); -- catering staff

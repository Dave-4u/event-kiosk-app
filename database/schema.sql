-- schema.sql: builds every table the Event Kiosk needs (MySQL 8 or MariaDB 10.6+).
-- Run it with: mysql -u kiosk -p event_kiosk < database/schema.sql   (WARNING: it deletes old tables first)

SET FOREIGN_KEY_CHECKS = 0;              -- switch off link checks for a moment so we can drop tables in any order
DROP TABLE IF EXISTS order_items;        -- remove the old order lines table, if there is one
DROP TABLE IF EXISTS orders;             -- remove the old orders table
DROP TABLE IF EXISTS menu_items;         -- remove the old menu table
DROP TABLE IF EXISTS menu_defaults;      -- remove the old default-menu list (v1.3)
DROP TABLE IF EXISTS guests;             -- remove the old guests table
DROP TABLE IF EXISTS staff;              -- remove the old staff table
DROP TABLE IF EXISTS events;             -- remove the old events table
SET FOREIGN_KEY_CHECKS = 1;              -- switch link checks back on

-- One row per event (a wedding, a birthday, a dinner...)
CREATE TABLE events (                                              -- start the events table
  id          INT AUTO_INCREMENT PRIMARY KEY,                      -- unique number for each event, made automatically
  name        VARCHAR(120) NOT NULL,                               -- the event name, like "Johnson Wedding"
  venue       VARCHAR(160) NOT NULL DEFAULT '',                    -- where it happens (can be empty)
  event_date  DATE NOT NULL,                                       -- the day of the event
  created_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP         -- when this row was added
);                                                                 -- end of events

-- Each guest gets a table, a seat and a random invite code to open the app
CREATE TABLE guests (                                              -- start the guests table
  id           INT AUTO_INCREMENT PRIMARY KEY,                     -- unique number for each guest
  event_id     INT NOT NULL,                                       -- which event they are invited to
  name         VARCHAR(120) NOT NULL,                              -- their full name
  table_no     INT NOT NULL,                                       -- their table number
  seat_no      INT NOT NULL,                                       -- their seat number at that table
  invite_code  VARCHAR(12) NOT NULL UNIQUE,                        -- the code on their invite card; no two guests share one
  created_at   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,       -- when this row was added
  CONSTRAINT fk_guest_event FOREIGN KEY (event_id) REFERENCES events(id) ON DELETE CASCADE, -- must point to a real event; deleting the event deletes its guests
  CONSTRAINT uq_event_seat UNIQUE (event_id, table_no, seat_no)    -- two guests can't have the same seat at the same event
);                                                                 -- end of guests

-- What the kitchen can serve at an event. available = 0 greys it out in the app
CREATE TABLE menu_items (                                          -- start the menu table
  id           INT AUTO_INCREMENT PRIMARY KEY,                     -- unique number for each menu item
  event_id     INT NOT NULL,                                       -- which event's menu it is on
  name         VARCHAR(120) NOT NULL,                              -- the dish or drink, like "Jollof Rice"
  description  VARCHAR(255) NOT NULL DEFAULT '',                   -- a short line about it
  category     ENUM('food','protein','small_chops','soft_drink','alcohol') NOT NULL DEFAULT 'food', -- v1.3: the menu section; this order is the order guests see
  available    TINYINT(1) NOT NULL DEFAULT 1,                      -- 1 = can be ordered, 0 = finished/unavailable
  created_at   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,       -- when this row was added
  CONSTRAINT fk_menu_event FOREIGN KEY (event_id) REFERENCES events(id) ON DELETE CASCADE -- must point to a real event
);                                                                 -- end of menu_items

-- Catering staff and admins. role decides what they can open; status decides if they can sign in at all
CREATE TABLE staff (                                               -- start the staff table
  id             INT AUTO_INCREMENT PRIMARY KEY,                   -- unique number for each person
  name           VARCHAR(120) NOT NULL,                            -- their name
  email          VARCHAR(160) NOT NULL UNIQUE,                     -- their login email; no two people share one
  password_hash  VARCHAR(100) NOT NULL,                            -- a bcrypt HASH of the password (the real password is never stored)
  role           ENUM('staff','admin') NOT NULL DEFAULT 'staff',   -- staff or admin
  status         ENUM('pending','approved','rejected','suspended') NOT NULL DEFAULT 'approved', -- sign-ups start 'pending'; only 'approved' can sign in; v1.3 adds 'suspended'
  is_owner       TINYINT(1) NOT NULL DEFAULT 0,                    -- 1 = the main admin (owner), the only one who can approve sign-ups
  created_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,     -- when this row was added
  INDEX idx_staff_status (status)                                  -- makes "show me everyone waiting for approval" fast
);                                                                 -- end of staff

-- An order from one guest. status moves: received -> being_handled -> resolved
CREATE TABLE orders (                                              -- start the orders table
  id           INT AUTO_INCREMENT PRIMARY KEY,                     -- the order number
  event_id     INT NOT NULL,                                       -- which event it belongs to
  guest_id     INT NOT NULL,                                       -- who ordered it
  status       ENUM('received','being_handled','resolved') NOT NULL DEFAULT 'received', -- where it is in the flow
  note         VARCHAR(255) NOT NULL DEFAULT '',                   -- an optional note from the guest
  handled_by   INT NULL,                                           -- which staff member took it (empty until someone does)
  resolved_by  INT NULL,                                           -- v1.3: which staff member marked it resolved
  resolved_by_name VARCHAR(120) NULL,                              -- v1.3: their name at that moment, kept even if the account is deleted later
  resolved_at  TIMESTAMP NULL DEFAULT NULL,                        -- v1.3: when it was marked resolved
  complaint    VARCHAR(255) NULL,                                  -- v1.3: what the guest said was wrong after it was resolved
  complaint_status ENUM('open','fixed') NULL,                      -- v1.3: empty = no complaint, open = waiting for staff, fixed = sorted
  complaint_at TIMESTAMP NULL DEFAULT NULL,                        -- v1.3: when the guest complained
  complaint_fixed_by INT NULL,                                     -- v1.3: who sorted the complaint
  complaint_fixed_at TIMESTAMP NULL DEFAULT NULL,                  -- v1.3: when it was sorted
  created_at   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,       -- when it was placed
  updated_at   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP, -- changes by itself on every update
  CONSTRAINT fk_order_event FOREIGN KEY (event_id) REFERENCES events(id) ON DELETE CASCADE, -- must point to a real event
  CONSTRAINT fk_order_guest FOREIGN KEY (guest_id) REFERENCES guests(id) ON DELETE CASCADE, -- must point to a real guest
  CONSTRAINT fk_order_staff FOREIGN KEY (handled_by) REFERENCES staff(id) ON DELETE SET NULL, -- if that staff is removed, just clear it
  CONSTRAINT fk_order_resolver FOREIGN KEY (resolved_by) REFERENCES staff(id) ON DELETE SET NULL, -- v1.3: same for the resolver (the name column keeps who it was)
  CONSTRAINT fk_order_fixer FOREIGN KEY (complaint_fixed_by) REFERENCES staff(id) ON DELETE SET NULL, -- v1.3: same for whoever sorted a complaint
  INDEX idx_order_status (status)                                  -- makes "show me all New orders" fast
);                                                                 -- end of orders

-- The lines inside an order (2 x Jollof Rice, 1 x Chapman ...)
CREATE TABLE order_items (                                         -- start the order lines table
  id            INT AUTO_INCREMENT PRIMARY KEY,                    -- unique number for each line
  order_id      INT NOT NULL,                                      -- which order this line is part of
  menu_item_id  INT NOT NULL,                                      -- which menu item
  qty           INT NOT NULL,                                      -- how many
  CONSTRAINT fk_oi_order FOREIGN KEY (order_id) REFERENCES orders(id) ON DELETE CASCADE, -- deleting an order deletes its lines
  CONSTRAINT fk_oi_menu FOREIGN KEY (menu_item_id) REFERENCES menu_items(id) ON DELETE RESTRICT, -- can't delete a dish that was ordered
  CONSTRAINT chk_qty CHECK (qty BETWEEN 1 AND 20)                  -- the database itself refuses silly amounts
);                                                                 -- end of order_items

-- v1.3: the default menu. Every NEW event gets a copy of these items (all switched on); the admin then switches off what isn't there
CREATE TABLE menu_defaults (                                       -- start the default-menu list
  id           INT AUTO_INCREMENT PRIMARY KEY,                     -- unique number (also the order items are copied in)
  name         VARCHAR(120) NOT NULL UNIQUE,                       -- the dish or drink; each name only once
  description  VARCHAR(255) NOT NULL DEFAULT '',                   -- a short line about it
  category     ENUM('food','protein','small_chops','soft_drink','alcohol') NOT NULL DEFAULT 'food' -- which menu section it goes in
);                                                                 -- end of menu_defaults

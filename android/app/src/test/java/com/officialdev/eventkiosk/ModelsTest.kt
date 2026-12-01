package com.officialdev.eventkiosk // same package as the app

import com.officialdev.eventkiosk.data.KioskJson // the JSON reader
import com.officialdev.eventkiosk.data.Order // an order
import com.officialdev.eventkiosk.data.OrderStatus // the three steps
import com.officialdev.eventkiosk.data.ServerUrl // address cleaner
import org.junit.Assert.assertEquals // "these must be equal"
import org.junit.Assert.assertNull // "this must be null"
import org.junit.Test // marks a test

class ModelsTest { // tests for reading server data
    private val json = // exactly what the server sends, built piece by piece:
        """{"id":7,"eventId":1,"status":"being_handled","note":"","createdAt":"2026-12-12 21:05:33",""" + // order basics
        """"updatedAt":"2026-12-12 21:06:10","handledBy":{"id":2,"name":"Kemi Okon"},""" + // who's handling it
        """"guest":{"id":1,"name":"Ada Johnson","table":4,"seat":3},""" + // who ordered
        """"items":[{"menuItemId":1,"name":"Jollof Rice","qty":2},{"menuItemId":4,"name":"Chapman","qty":1}],""" + // what they ordered
        """"somethingNew":true}""" // exactly what the server sends (plus an unknown field, which must be ignored)

    @Test fun parsesServerOrder() { // JSON -> Order
        val o = KioskJson.decodeFromString<Order>(json) // read it
        assertEquals(OrderStatus.BEING_HANDLED, o.orderStatus) // status understood
        assertEquals("#007", o.number) // nice number
        assertEquals("21:05", o.timeLabel) // nice time
        assertEquals(3, o.itemCount) // 2 + 1
        assertEquals("Kemi Okon", o.handledBy?.name) // who has it
    } // end of test

    @Test fun statusMapping() { // server text -> step
        assertEquals(OrderStatus.RECEIVED, OrderStatus.from("received")) // step 1
        assertEquals(OrderStatus.RESOLVED, OrderStatus.from("resolved")) // step 3
        assertEquals(OrderStatus.RECEIVED, OrderStatus.from("weird")) // unknown -> step 1
        assertEquals("Being handled", OrderStatus.BEING_HANDLED.label) // label for people
    } // end of test

    @Test fun serverUrlIsCleanedUp() { // typed addresses
        assertEquals("http://192.168.0.5:4000", ServerUrl.normalize(" 192.168.0.5:4000/ ")) // adds http, trims
        assertEquals("https://kiosk.example.com", ServerUrl.normalize("https://kiosk.example.com")) // keeps https
        assertNull(ServerUrl.normalize("")) // empty refused
        assertNull(ServerUrl.normalize("http://my server")) // spaces refused
    } // end of test
} // end of ModelsTest

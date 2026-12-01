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
        assertEquals("https://calm-river-demo.trycloudflare.com", ServerUrl.normalize("calm-river-demo.trycloudflare.com/")) // tunnel link: https added
        assertEquals("http://localhost:4000", ServerUrl.normalize("localhost:4000")) // own computer: http
        assertEquals("http://my-pc", ServerUrl.normalize("my-pc")) // local name: http
    } // end of test

    @Test fun signUpFormIsCheckedLikeTheServer() { // the phone-side check
        assertNull(AppViewModel.signUpProblem("Chioma Eze", "chioma@kiosk.test", "Waiter2026Ok", "Waiter2026Ok")) // good
        assertEquals("What's your name?", AppViewModel.signUpProblem(" ", "c@k.test", "Waiter2026Ok", "Waiter2026Ok")) // no name
        assertEquals("That email doesn't look right.", AppViewModel.signUpProblem("C", "nope", "Waiter2026Ok", "Waiter2026Ok")) // bad email
        assertEquals("The password must be at least 10 characters.", AppViewModel.signUpProblem("C", "c@k.test", "short1", "short1")) // short
        assertEquals("The password must contain at least one number.", AppViewModel.signUpProblem("C", "c@k.test", "NoNumbersHere", "NoNumbersHere")) // no digit
        assertEquals("The password must contain at least one letter.", AppViewModel.signUpProblem("C", "c@k.test", "1234567890", "1234567890")) // no letter
        assertEquals("The two passwords don't match.", AppViewModel.signUpProblem("C", "c@k.test", "Waiter2026Ok", "Waiter2026OK")) // typo
    } // end of test
} // end of ModelsTest

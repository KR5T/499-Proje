package edu.baskent.lanlink.common;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class ParserTest {

    @Test void msgWithSpaces() throws Exception {
        Message m = Parser.parseLine("MSG ALL Hello everyone");
        assertEquals(Command.MSG, m.command());
        assertArrayEquals(new String[]{"ALL", "Hello everyone"}, m.fields(2));
    }

    @Test void roundTrip() throws Exception {
        String line = "FILE_OFFER ayse report.pdf 10485760 6001";
        assertEquals(line + "\n", Parser.parseLine(line).toLine());
    }

    /** Komut tablosundaki her satır parse edilip aynı satıra geri çevrilebilmeli. */
    @ParameterizedTest
    @ValueSource(strings = {
        "JOIN ali",
        "MSG ALL Hello everyone",
        "MSG ali ALL Hello everyone",
        "MSG ali PM selam",
        "LIST",
        "BYE",
        "USERS ali,ayse,mehmet",
        "PING 1 1733480000000",
        "PONG 1 1733480000000",
        "FILE_OFFER ayse report.pdf 10485760 6001",
        "FILE_OFFER ali report.pdf 10485760 192.168.1.31 6001",
        "FILE_ACCEPT ali report.pdf",
        "FILE_REJECT ali report.pdf",
        "OK JOIN",
        "ERR 409 NICK_TAKEN",
        "SERVER_HERE 192.168.1.20 5050 lab",
        "HEARTBEAT ali",
        "DISCOVER"
    })
    void everyTableLineRoundTrips(String line) throws Exception {
        assertEquals(line + "\n", Parser.parseLine(line).toLine());
    }

    @Test void turkishRoundTrip() throws Exception {
        String line = "MSG ALL şişli çiçek ĞÜŞİÖÇ ğüşıöç";
        Message m = Parser.parseLine(line);
        assertEquals("şişli çiçek ĞÜŞİÖÇ ğüşıöç", m.fields(2)[1]);
        // UTF-8 baytlarına çevirip geri okununca aynı satır çıkmalı (ağdaki yol budur)
        byte[] wire = m.toLine().getBytes(StandardCharsets.UTF_8);
        assertEquals(line + "\n", new String(wire, StandardCharsets.UTF_8));
    }

    @Test void stripsCarriageReturn() throws Exception {
        assertEquals("ALL selam", Parser.parseLine("MSG ALL selam\r").rest());
    }

    @Test void unknownCommand() {
        var e = assertThrows(ProtocolException.class, () -> Parser.parseLine("HELLO x"));
        assertEquals(ErrorCode.BAD_REQUEST, e.error);
    }

    @Test void lowercaseCommandRejected() {
        assertThrows(ProtocolException.class, () -> Parser.parseLine("join ali"));
    }

    @Test void emptyAndNull() {
        assertThrows(ProtocolException.class, () -> Parser.parseLine(""));
        assertThrows(ProtocolException.class, () -> Parser.parseLine("   "));
        assertThrows(ProtocolException.class, () -> Parser.parseLine(null));
    }

    @Test void tooLong() {
        String line = "MSG ALL " + "a".repeat(5000);
        var e = assertThrows(ProtocolException.class, () -> Parser.parseLine(line));
        assertEquals(ErrorCode.LINE_TOO_LONG, e.error);
    }

    @Test void lengthIsCountedInBytes() {
        // 2100 × "ş" = 4200 bayt (UTF-8'de her biri 2 bayt), 2100 karakter
        String line = "MSG ALL " + "ş".repeat(2100);
        var e = assertThrows(ProtocolException.class, () -> Parser.parseLine(line));
        assertEquals(ErrorCode.LINE_TOO_LONG, e.error);
    }

    @Test void missingField() {
        var e = assertThrows(ProtocolException.class, () -> Parser.parseLine("MSG ALL").fields(2));
        assertEquals(ErrorCode.BAD_REQUEST, e.error);
    }

    @Test void noFieldsWhenRestEmpty() throws Exception {
        assertEquals(0, Parser.parseLine("LIST").fields(0).length);
        assertThrows(ProtocolException.class, () -> Parser.parseLine("JOIN").fields(1));
    }

    @Test void messageOfJoinsFields() {
        assertEquals("FILE_OFFER ayse report.pdf 10485760 6001\n",
                Message.of(Command.FILE_OFFER, "ayse", "report.pdf", 10485760L, 6001).toLine());
        assertEquals("LIST\n", Message.of(Command.LIST).toLine());
    }

    @Test void errorLine() {
        assertEquals("ERR 409 NICK_TAKEN", ErrorCode.NICK_TAKEN.toLine());
    }

    @Test void datagramPrefix() {
        assertNull(Parser.parseDatagram("HELLO"));
        assertNull(Parser.parseDatagram("LANLINK/2 DISCOVER"));
        assertNull(Parser.parseDatagram("LANLINK/1 NOPE"));
        assertEquals(Command.DISCOVER, Parser.parseDatagram("LANLINK/1 DISCOVER").command());
    }

    @Test void datagramRoundTrip() {
        Message m = Message.of(Command.SERVER_HERE, "192.168.1.20", Constants.TCP_PORT, "lab");
        String text = Parser.toDatagram(m);
        assertEquals("LANLINK/1 SERVER_HERE 192.168.1.20 5050 lab", text);
        assertEquals(m, Parser.parseDatagram(text));
    }

    @Test void nick() {
        assertTrue(Parser.validNick("ali_01"));
        assertFalse(Parser.validNick("al"));
        assertFalse(Parser.validNick("ali efe"));
        assertFalse(Parser.validNick("a".repeat(17)));
        assertFalse(Parser.validNick("şule"));
        assertFalse(Parser.validNick(null));
    }
}

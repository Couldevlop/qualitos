package com.openlab.qualitos.quality.storyboard.domain;

/** Une période qui n'est pas un mois « MM/AAAA ». */
public class InvalidStoryboardMonthException extends RuntimeException {

    public InvalidStoryboardMonthException(String text) {
        super("Période attendue au format MM/AAAA (reçu : " + (text == null ? "rien" : "« " + text + " »") + ")");
    }
}

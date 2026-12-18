package com.openlab.qualitos.quality.procedure.infrastructure.render;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Un schéma décrit une fois, dessiné deux fois : en vectoriel dans le PDF, en image
 * dans le document Word. Les coordonnées sont celles de la maquette (origine en haut
 * à gauche, ordonnées vers le bas), si bien que le schéma exporté reprend trait pour
 * trait celui de l'écran.
 */
final class Drawing {

    /** Une couleur RVB. */
    record Rgb(int r, int g, int b) {
        static Rgb hex(String h) {
            int v = Integer.parseInt(h.substring(1), 16);
            return new Rgb((v >> 16) & 0xFF, (v >> 8) & 0xFF, v & 0xFF);
        }
    }

    sealed interface Shape permits Box, Poly, Text {
    }

    /** Rectangle aux angles arrondis de {@code radius} ; {@code topOnly} n'arrondit que le haut. */
    record Box(double x, double y, double w, double h, double radius, boolean topOnly,
               Rgb fill, Rgb stroke, double strokeWidth) implements Shape {
    }

    /** Ligne brisée ou polygone ; {@code arrow} pose une pointe de flèche au dernier point. */
    record Poly(List<double[]> points, boolean closed, Rgb fill, Rgb stroke, double strokeWidth,
                boolean arrow) implements Shape {
    }

    /** Une ligne de texte posée sur sa ligne de base, centrée sur {@code x} ou alignée à gauche. */
    record Text(String text, double x, double baseline, double size, Rgb color, boolean bold,
                boolean centered) implements Shape {
    }

    static final Rgb WHITE = Rgb.hex("#FFFFFF");
    static final Rgb INK = Rgb.hex("#16202E");
    static final Rgb ARROW = Rgb.hex("#5D6978");

    private final double width;
    private final double height;
    private final List<Shape> shapes = new ArrayList<>();

    Drawing(double width, double height) {
        this.width = width;
        this.height = height;
        shapes.add(new Box(0, 0, width, height, 0, false, WHITE, null, 0));
    }

    double width() {
        return width;
    }

    double height() {
        return height;
    }

    List<Shape> shapes() {
        return Collections.unmodifiableList(shapes);
    }

    List<String> texts() {
        return shapes.stream().filter(Text.class::isInstance).map(s -> ((Text) s).text()).toList();
    }

    void add(Shape s) {
        shapes.add(s);
    }

    /** Trait gris terminé par une flèche. */
    void arrow(double[]... points) {
        shapes.add(new Poly(List.of(points), false, null, ARROW, 1.5, true));
    }

    /** Trait gris sans flèche (liaisons de l'organigramme). */
    void line(double[]... points) {
        shapes.add(new Poly(List.of(points), false, null, ARROW, 1.5, false));
    }

    /** Un bloc de lignes centré verticalement sur {@code y}, comme le texte des schémas de la maquette. */
    void label(List<String> lines, double x, double y, double size, Rgb color, boolean bold) {
        double lh = size * 1.25;
        double y0 = y - (lines.size() - 1) * lh / 2 + size * .35;
        for (int i = 0; i < lines.size(); i++) {
            shapes.add(new Text(lines.get(i), x, y0 + i * lh, size, color, bold, true));
        }
    }

    static double[] pt(double x, double y) {
        return new double[] {x, y};
    }
}

package tn.fss.louagelive.client.voyageur;

import javafx.scene.canvas.Canvas;
import javafx.scene.canvas.GraphicsContext;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import tn.fss.louagelive.common.Ville;

import java.util.HashMap;
import java.util.Map;

public class CarteCanvas extends Canvas {
    private static final double LAT_MIN = 33.5, LAT_MAX = 37.2, LON_MIN = 9.4, LON_MAX = 11.4;
    private final Map<String, double[]> positions = new HashMap<>();
    private final Map<String, String> etats = new HashMap<>();

    public CarteCanvas(double largeur, double hauteur) {
        super(largeur, hauteur);
        dessiner();
    }

    public void majPosition(String id, double lat, double lon, String etat) {
        positions.put(id, new double[]{lat, lon});
        etats.put(id, etat);
        dessiner();
    }

    private double x(double lon) { return 30 + (lon - LON_MIN) / (LON_MAX - LON_MIN) * (getWidth() - 60); }
    private double y(double lat) { return 30 + (LAT_MAX - lat) / (LAT_MAX - LAT_MIN) * (getHeight() - 60); }

    private void dessiner() {
        GraphicsContext g = getGraphicsContext2D();
        g.clearRect(0, 0, getWidth(), getHeight());
        g.setFill(Color.web("#0F1B26"));
        g.fillRoundRect(0, 0, getWidth(), getHeight(), 20, 20);

        // routes depuis Sfax
        g.setStroke(Color.web("#2E4A60"));
        g.setLineWidth(4);
        for (Ville v : new Ville[]{Ville.TUNIS, Ville.SOUSSE, Ville.GABES}) {
            g.strokeLine(x(Ville.SFAX.lon), y(Ville.SFAX.lat), x(v.lon), y(v.lat));
        }

        // villes
        g.setFont(Font.font("Segoe UI", FontWeight.BOLD, 13));
        for (Ville v : Ville.values()) {
            boolean sfax = v == Ville.SFAX;
            g.setFill(sfax ? Color.web("#E3A72F") : Color.web("#BCC8D2"));
            double r = sfax ? 7 : 5;
            g.fillOval(x(v.lon) - r, y(v.lat) - r, 2 * r, 2 * r);
            g.fillText(v.name(), x(v.lon) + 10, y(v.lat) + 4);
        }

        // louages en route
        for (Map.Entry<String, double[]> e : positions.entrySet()) {
            String etat = etats.get(e.getKey());
            if (!"EN_ROUTE".equals(etat) && !"ARRIVE".equals(etat)) continue;
            double px = x(e.getValue()[1]), py = y(e.getValue()[0]);
            Color c = "EN_ROUTE".equals(etat) ? Color.web("#E3A72F") : Color.web("#2ECC71");
            g.setFill(c.deriveColor(0, 1, 1, 0.25));
            g.fillOval(px - 14, py - 14, 28, 28);          // halo
            g.setFill(c);
            g.fillOval(px - 7, py - 7, 14, 14);
            g.setFill(Color.web("#F6F3EC"));
            g.fillText(e.getKey(), px + 14, py - 8);
        }
    }
}
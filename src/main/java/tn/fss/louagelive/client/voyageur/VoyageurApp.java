package tn.fss.louagelive.client.voyageur;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.Stage;
import tn.fss.louagelive.client.jms.JmsAbonne;
import tn.fss.louagelive.client.tcp.ChatClient;
import tn.fss.louagelive.common.*;

import javax.jms.JMSException;
import javax.jms.MapMessage;
import javax.jms.Message;
import java.io.IOException;
import java.net.URL;
import java.rmi.registry.LocateRegistry;
import java.time.LocalTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public class VoyageurApp extends Application {
    private StationService station;
    private JmsAbonne jms;
    private ChatClient chat;
    private Reservation reservation;
    private String nom;

    private final ExecutorService arrierePlan = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "appels-rmi");
        t.setDaemon(true);
        return t;
    });

    private final TextField nomField = new TextField();
    private final ComboBox<String> trajetBox = new ComboBox<>();
    private final VBox louagesBox = new VBox(10);
    private final Label attenteLabel = new Label("Choisissez un trajet");
    private final ListView<String> notifications = new ListView<>();
    private final TextArea chatArea = new TextArea();
    private final TextField chatField = new TextField();
    private final CarteCanvas carte = new CarteCanvas(340, 260);

    public static void main(String[] args) { launch(args); }

    @Override
    public void start(Stage stage) {
        try {
            station = (StationService) LocateRegistry.getRegistry(Config.HOST, Config.RMI_PORT).lookup(Config.RMI_NAME);
            jms = new JmsAbonne();
            trajetBox.getItems().setAll(station.getTrajets());
        } catch (Exception e) {
            new Alert(Alert.AlertType.ERROR, "Serveur injoignable : " + e.getMessage()).showAndWait();
            Platform.exit();
            return;
        }
        trajetBox.getSelectionModel().selectFirst();

        // ---------- En-tête ----------
        Label titre1 = new Label("Louage");
        titre1.getStyleClass().add("app-title");
        Label titre2 = new Label("Live");
        titre2.getStyleClass().add("app-title-accent");
        Label sousTitre = new Label("Réservez votre place, suivez votre louage en direct");
        sousTitre.getStyleClass().add("app-sub");
        HBox titre = new HBox(0, titre1, titre2);
        VBox blocTitre = new VBox(2, titre, sousTitre);

        nomField.setPromptText("Votre nom");
        nomField.setPrefWidth(160);
        Button suivreBtn = new Button("Suivre ce trajet");
        suivreBtn.getStyleClass().add("btn-primary");
        suivreBtn.setOnAction(e -> suivreTrajet());
        Label lNom = new Label("Nom");
        lNom.getStyleClass().add("form-label");
        Label lTrajet = new Label("Trajet");
        lTrajet.getStyleClass().add("form-label");
        HBox formulaire = new HBox(10, lNom, nomField, lTrajet, trajetBox, suivreBtn);
        formulaire.setAlignment(Pos.CENTER_RIGHT);

        Region espace = new Region();
        HBox.setHgrow(espace, Priority.ALWAYS);
        HBox entete = new HBox(16, blocTitre, espace, formulaire);
        entete.setAlignment(Pos.CENTER_LEFT);
        entete.getStyleClass().add("header");

        // ---------- Colonne des louages ----------
        Button reserverBtn = new Button("Réserver une place");
        reserverBtn.getStyleClass().add("btn-primary");
        Button presentBtn = new Button("Je suis à la station");
        presentBtn.getStyleClass().add("btn-ok");
        Button annulerBtn = new Button("Annuler");
        annulerBtn.getStyleClass().add("btn-ghost");
        reserverBtn.setOnAction(e -> reserver());
        presentBtn.setOnAction(e -> confirmerPresence());
        annulerBtn.setOnAction(e -> annuler());
        attenteLabel.getStyleClass().add("attente");

        VBox gauche = new VBox(12, section("LOUAGES EN STATION"), louagesBox, attenteLabel,
                new HBox(10, reserverBtn, presentBtn, annulerBtn));
        gauche.getStyleClass().add("panel");

        // ---------- Colonne carte + notifications ----------
        notifications.getStyleClass().add("notifs");
        notifications.setPrefHeight(200);
        VBox droite = new VBox(10, section("CARTE EN DIRECT"), carte, section("NOTIFICATIONS"), notifications);
        droite.getStyleClass().add("panel");
        droite.setPrefWidth(372);

        // ---------- Chat ----------
        chatArea.setEditable(false);
        chatArea.setPrefRowCount(5);
        chatArea.setWrapText(true);
        chatField.setPromptText("Message au chauffeur et aux passagers... (Entrée pour envoyer)");
        chatField.setOnAction(e -> {
            if (chat != null) { chat.envoyer(chatField.getText()); chatField.clear(); }
        });
        VBox bas = new VBox(8, section("CHAT DU LOUAGE"), chatArea, chatField);
        bas.getStyleClass().add("panel");

        // ---------- Assemblage ----------
        HBox milieu = new HBox(14, gauche, droite);
        HBox.setHgrow(gauche, Priority.ALWAYS);
        VBox contenu = new VBox(14, milieu, bas);
        contenu.setPadding(new Insets(14));

        BorderPane racine = new BorderPane();
        racine.setTop(entete);
        racine.setCenter(contenu);

        Scene scene = new Scene(racine, 1020, 820);
        URL css = getClass().getResource("/louagelive.css");
        if (css != null) scene.getStylesheets().add(css.toExternalForm());
        stage.setScene(scene);
        stage.setTitle("LouageLive - Voyageur");
        stage.show();
    }

    private Label section(String texte) {
        Label l = new Label(texte);
        l.getStyleClass().add("section-title");
        return l;
    }

    // ---------- Abonnements JMS ----------

    private void suivreTrajet() {
        nom = nomField.getText().trim();
        if (nom.isEmpty()) { notifier("Entrez d'abord votre nom"); return; }
        String trajet = trajetBox.getValue();
        try {
            jms.abonnerTrajet(trajet, m -> Platform.runLater(() -> surEvenementTrajet(m)));
            jms.abonnerConfirmations(nom, m -> Platform.runLater(() -> notifier(JmsAbonne.texte(m))));
            jms.abonnerPositions(m -> Platform.runLater(() -> surPosition(m)));
            notifier("Abonné au trajet " + trajet);
            rafraichir();
        } catch (Exception e) {
            notifier("Erreur JMS : " + e.getMessage());
        }
    }

    private void surEvenementTrajet(Message m) {
        try {
            MapMessage mm = (MapMessage) m;
            if (!"ETAT".equals(mm.getString("type"))) notifier(mm.getString("texte"));
        } catch (JMSException e) {
            notifier("Message illisible");
        }
        rafraichir();
    }

    private void surPosition(Message m) {
        try {
            MapMessage mm = (MapMessage) m;
            carte.majPosition(mm.getString("louageId"), mm.getDouble("lat"), mm.getDouble("lon"), mm.getString("etat"));
        } catch (JMSException ignored) { }
    }

    // ---------- Actions RMI ----------

    private void reserver() {
        if (nom == null) { notifier("Cliquez d'abord sur « Suivre ce trajet »"); return; }
        String trajet = trajetBox.getValue();
        async(() -> station.reserverPlace(nom, trajet), r -> {
            reservation = r;
            ouvrirChat(r.getLouageId());
            rafraichir();
        });
    }

    private void confirmerPresence() {
        if (reservation == null) { notifier("Aucune réservation en cours"); return; }
        String id = reservation.getId();
        async(() -> { station.confirmerPresence(id); return id; }, x -> { });
    }

    private void annuler() {
        if (reservation == null) { notifier("Aucune réservation en cours"); return; }
        String id = reservation.getId();
        async(() -> { station.annulerReservation(id); return id; }, x -> { reservation = null; rafraichir(); });
    }

    private void rafraichir() {
        String trajet = trajetBox.getValue();
        async(() -> station.getLouages(trajet), this::afficherLouages);
        async(() -> station.estimerAttenteMinutes(trajet), min -> attenteLabel.setText(
                min < 0 ? "Aucun louage en remplissage"
                        : min == 0 ? "Départ imminent !" : "Départ estimé dans ~" + min + " min"));
    }

    private void afficherLouages(List<Louage> louages) {
        louagesBox.getChildren().clear();
        for (Louage l : louages) {
            String cle = l.getEtat().name().toLowerCase();
            int occupees = Louage.CAPACITE - l.placesRestantes();

            Label titre = new Label(l.getId() + "  ·  " + l.getChauffeur());
            titre.getStyleClass().add("fiche-titre");
            Label badge = new Label(libelle(l.getEtat()));
            badge.getStyleClass().addAll("badge", "badge-" + cle);
            Region esp = new Region();
            HBox.setHgrow(esp, Priority.ALWAYS);
            HBox ligne = new HBox(8, titre, esp, badge);
            ligne.setAlignment(Pos.CENTER_LEFT);

            ProgressBar barre = new ProgressBar(occupees / (double) Louage.CAPACITE);
            barre.setMaxWidth(Double.MAX_VALUE);
            barre.getStyleClass().add("bar-" + cle);

            Label sous = new Label(l.getMatricule() + "     " + occupees + " / " + Louage.CAPACITE + " places");
            sous.getStyleClass().add("fiche-sub");

            VBox fiche = new VBox(7, ligne, barre, sous);
            fiche.getStyleClass().addAll("fiche", "etat-" + cle);
            louagesBox.getChildren().add(fiche);
        }
    }

    private String libelle(EtatLouage e) {
        switch (e) {
            case EN_REMPLISSAGE: return "EN REMPLISSAGE";
            case COMPLET:        return "COMPLET";
            case EN_ROUTE:       return "EN ROUTE";
            case ARRIVE:         return "ARRIVÉ";
            default:             return "EN ATTENTE";
        }
    }

    // ---------- Chat TCP ----------

    private void ouvrirChat(String louageId) {
        if (chat != null) chat.close();
        chat = new ChatClient();
        chatArea.clear();
        try {
            chat.connecter(Config.HOST, Config.TCP_PORT, louageId, nom,
                    ligne -> Platform.runLater(() -> chatArea.appendText(ligne + "\n")));
        } catch (IOException e) {
            notifier("Chat indisponible : " + e.getMessage());
            chat = null;
        }
    }

    // ---------- Utilitaires ----------

    private void notifier(String texte) {
        notifications.getItems().add(0, LocalTime.now().withNano(0) + "   " + texte);
    }

    /** Exécute un appel RMI hors du thread JavaFX, puis affiche le résultat dans le thread JavaFX. */
    private <T> void async(Callable<T> appel, Consumer<T> succes) {
        arrierePlan.submit(() -> {
            try {
                T resultat = appel.call();
                Platform.runLater(() -> succes.accept(resultat));
            } catch (ReservationException e) {
                Platform.runLater(() -> notifier("⚠ " + e.getMessage()));
            } catch (Exception e) {
                Platform.runLater(() -> notifier("Erreur réseau : " + e.getMessage()));
            }
        });
    }

    @Override
    public void stop() {
        if (chat != null) chat.close();
        if (jms != null) jms.close();
        arrierePlan.shutdownNow();
    }
}
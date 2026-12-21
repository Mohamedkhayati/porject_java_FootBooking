package foot;

import static foot.FacadeBooking.quand;

import java.math.BigDecimal;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import javafx.application.Application;
import javafx.geometry.*;
import javafx.scene.*;
import javafx.scene.canvas.Canvas;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.stage.Stage;

public final class FootBooking extends Application {
  private Depot depot;
  private FacadeBooking app;
  private final BorderPane root = new BorderPane();
  private final String[] titres = {
    "Planning", "Matchs ouverts", "Mes réservations", "Alertes", "Gestion"
  };
  private String profil, filtre = "Tous les terrains";
  private LocalDate date;
  private Terrain terrain;
  private int heure = 19, groupe = 8, page = 0;
  private boolean option = false, publicMatch = true;
  private final Label feedback = label("", "status");
  private final Observateur vue = e -> afficher();
  private final Observateur retour = e -> feedback.setText("✓  " + e);
  private Stage fenetre;

  @Override
  public void start(Stage stage) throws Exception {
    fenetre = stage;
    Locale.setDefault(Locale.FRANCE);
    var dir = Path.of(System.getProperty("user.home"), ".footbooking");
    Files.createDirectories(dir);
    depot = new SQLite(dir.resolve("centre.db").toString());
    app = new FacadeBooking(depot, Clock.systemDefaultZone());
    app.demo();
    profil = app.joueurs().getFirst();
    date = app.maintenant().toLocalDate().plusDays(1);
    terrain = app.terrains().get(1);
    app.abonner(vue);
    app.abonner(retour);
    Scene scene = new Scene(root, 1180, 780);
    scene
        .getStylesheets()
        .add(Objects.requireNonNull(getClass().getResource("/style.css")).toExternalForm());
    stage.setTitle("FootBooking   •   Centre de foot à cinq");
    stage.setScene(scene);
    stage.setMinWidth(960);
    stage.setMinHeight(660);
    afficher();
    stage.show();
  }

  @Override
  public void stop() {
    if (app != null) {
      app.desabonner(vue);
      app.desabonner(retour);
    }
    if (depot != null) depot.close();
  }

  private static Label label(String s, String style) {
    var l = new Label(s);
    l.getStyleClass().add(style);
    l.setWrapText(true);
    return l;
  }

  private static VBox col(int n, Node... items) {
    return new VBox(n, items);
  }

  private static HBox row(int n, Node... items) {
    var h = new HBox(n, items);
    h.setAlignment(Pos.CENTER_LEFT);
    return h;
  }

  private static Region espace() {
    var r = new Region();
    HBox.setHgrow(r, Priority.ALWAYS);
    return r;
  }

  private static VBox carte(Node... items) {
    var box = col(13, items);
    box.getStyleClass().add("card");
    return box;
  }

  private void tenter(Runnable action) {
    try {
      action.run();
    } catch (RuntimeException e) {
      String msg =
          e instanceof NumberFormatException ? "Saisissez un montant valide." : e.getMessage();
      afficher();
      var a = new Alert(Alert.AlertType.WARNING, msg, ButtonType.OK);
      a.initOwner(fenetre);
      a.setHeaderText("Opération impossible");
      a.showAndWait();
    }
  }

  private Button bouton(String texte, String style, Runnable action) {
    var b = new Button(texte);
    b.getStyleClass().add(style);
    b.setOnAction(e -> tenter(action));
    return b;
  }

  private void confirmer(String texte, Runnable action) {
    var a = new Alert(Alert.AlertType.CONFIRMATION, texte, ButtonType.YES, ButtonType.NO);
    a.initOwner(fenetre);
    a.setHeaderText("Confirmer cette action ?");
    if (a.showAndWait().orElse(ButtonType.NO) == ButtonType.YES) action.run();
  }

  private static String prix(BigDecimal p) {
    return p.setScale(3).toPlainString().replace('.', ',') + " DT";
  }

  private static String h(int v) {
    return "%02d:00".formatted(v);
  }

  private void aller(int i) {
    page = i;
    feedback.setText("");
    afficher();
  }

  private void afficher() {
    var side =
        col(
            9,
            label("FootBooking", "logo"),
            label("CENTRE   /   FOOT À 5", "smallLight"),
            new Region());
    side.getStyleClass().add("side");
    side.setPrefWidth(208);
    for (int i = 0; i < titres.length; i++) {
      int n = i;
      var b = bouton(titres[i], i == page ? "active" : "nav", () -> aller(n));
      b.setMaxWidth(Double.MAX_VALUE);
      side.getChildren().add(b);
    }
    var reste = new Region();
    VBox.setVgrow(reste, Priority.ALWAYS);
    var choix = new ComboBox<String>();
    choix.getItems().addAll(app.joueurs());
    choix.setValue(profil);
    choix.setMaxWidth(Double.MAX_VALUE);
    choix.setOnAction(
        e -> {
          profil = choix.getValue();
          aller(page);
        });
    side.getChildren()
        .addAll(
            reste,
            label("PROFIL ACTIF", "smallLight"),
            choix,
            bouton(
                "+  Nouveau profil",
                "nav",
                () -> {
                  var dialog = new TextInputDialog();
                  dialog.initOwner(fenetre);
                  dialog.setHeaderText("Nom du joueur");
                  dialog
                      .showAndWait()
                      .ifPresent(
                          n -> {
                            app.ajouterJoueur(n.strip());
                            profil = n.strip();
                            afficher();
                          });
                }),
            label("Mode local  •  Démo", "smallLight"));
    root.setLeft(side);
    var body =
        col(
            17,
            row(
                10,
                label(titres[page], "title"),
                espace(),
                feedback,
                bouton("Actualiser", "soft", this::afficher)));
    body.setPadding(new Insets(24));
    body.setMinWidth(700);
    if (page == 0) planning(body);
    else if (page == 3) {
      var alerts = app.alertes(profil);
      if (alerts.isEmpty())
        body.getChildren().add(carte(label("Aucune alerte pour " + profil + ".", "muted")));
      for (String s : alerts) body.getChildren().add(carte(label(s, "strong")));
    } else if (page == 4) gestion(body);
    else liste(body);
    var scroll = new ScrollPane(body);
    scroll.setFitToWidth(true);
    root.setCenter(scroll);
  }

  private Canvas pitch() {
    Canvas cv = new Canvas(170, 88);
    var g = cv.getGraphicsContext2D();
    g.setStroke(Color.web("#78bf9f"));
    g.strokeRect(2, 2, 166, 84);
    g.strokeLine(85, 2, 85, 86);
    g.strokeOval(67, 26, 36, 36);
    g.strokeRect(2, 23, 22, 42);
    g.strokeRect(146, 23, 22, 42);
    for (int i = 0; i < 10; i++) {
      int x = new int[] {12, 39, 39, 65, 65, 148, 122, 122, 96, 96}[i];
      int y = new int[] {40, 17, 63, 26, 55, 40, 17, 63, 26, 55}[i];
      g.setFill(Color.web(i < 5 ? "#ceff78" : "#ffffff"));
      if (i < groupe) g.fillOval(x, y, 9, 9);
      else g.strokeOval(x, y, 9, 9);
    }
    return cv;
  }

  private HBox dates() {
    var picker = new DatePicker(date);
    picker.setEditable(false);
    picker.setPrefWidth(160);
    picker.setOnAction(
        e -> {
          if (picker.getValue() != null) {
            date = picker.getValue();
            afficher();
          }
        });
    return row(
        7,
        bouton(
            "‹",
            "soft",
            () -> {
              date = date.minusDays(1);
              afficher();
            }),
        picker,
        bouton(
            "›",
            "soft",
            () -> {
              date = date.plusDays(1);
              afficher();
            }),
        bouton(
            "Aujourd’hui",
            "soft",
            () -> {
              date = LocalDate.now();
              afficher();
            }),
        bouton(
            "Demain",
            "soft",
            () -> {
              date = LocalDate.now().plusDays(1);
              afficher();
            }));
  }

  private static String places(int n) {
    return n == 0 ? "Complet" : n == 1 ? "1 place libre" : n + " places libres";
  }

  private void planning(VBox body) {
    var ts = app.terrains();
    terrain =
        ts.stream().filter(t -> t.nom().equals(terrain.nom())).findFirst().orElse(ts.getFirst());
    var debut = date.atTime(heure, 0);
    var rs = app.reservations();
    var hero =
        row(
            12,
            col(
                6,
                label("FOOT À CINQ     /     60 MIN", "smallLight"),
                label("Organisez votre match", "heroText"),
                label(
                    date.format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRANCE))
                        + "   •   "
                        + ts.size()
                        + " terrains",
                    "light")),
            espace(),
            pitch());
    hero.getStyleClass().add("hero");
    body.getChildren().addAll(hero, dates());
    var grid = new GridPane();
    grid.setHgap(7);
    grid.setVgap(6);
    grid.setPadding(new Insets(3));
    int start = heure < 16 ? 8 : 16, end = start == 8 ? 15 : 22;
    for (int j = start; j <= end; j++) grid.add(label(h(j), "muted"), 0, j - start + 1);
    int x = 1;
    boolean autorise = false;
    for (var t : ts) {
      var ferme = app.fermetures(t.nom());
      var titre = label(t.nom(), "strong");
      titre.setMaxWidth(117);
      grid.add(titre, x, 0);
      for (int j = start; j <= end; j++) {
        int k = j;
        var d = date.atTime(j, 0);
        boolean choisi = t.equals(terrain) && j == heure;
        boolean occupe =
            rs.stream()
                .anyMatch(r -> !r.annulee() && r.debut().equals(d) && r.terrain().equals(t.nom()));
        String etat =
            !d.isAfter(app.maintenant())
                ? "Passé"
                : ferme.contains(d) ? "Entretien" : occupe ? "Réservé" : "Libre";
        boolean libre = etat.equals("Libre");
        if (choisi) autorise = libre;
        var b =
            bouton(
                choisi && libre ? "✓ Choisi" : etat,
                libre ? (choisi ? "chosen" : "free") : "busy",
                () -> {
                  terrain = t;
                  heure = k;
                  aller(0);
                });
        b.setDisable(!libre);
        b.setMinWidth(108);
        b.setMaxWidth(Double.MAX_VALUE);
        GridPane.setHgrow(b, Priority.ALWAYS);
        grid.add(b, x, j - start + 1);
      }
      x++;
    }
    var sc = new ScrollPane(grid);
    sc.setFitToWidth(true);
    sc.setPrefViewportHeight(365);
    sc.setMinWidth(260);
    var disponibilites =
        carte(
            row(
                7,
                bouton(
                    "08 – 15 h",
                    start == 8 ? "primary" : "soft",
                    () -> {
                      heure = 10;
                      afficher();
                    }),
                bouton(
                    "16 – 22 h",
                    start == 16 ? "primary" : "soft",
                    () -> {
                      heure = 19;
                      afficher();
                    })),
            sc);
    HBox.setHgrow(disponibilites, Priority.ALWAYS);
    disponibilites.setMinWidth(270);
    var opt = new CheckBox("Chasubles   +10 DT");
    opt.setSelected(option);
    opt.setOnAction(
        e -> {
          option = opt.isSelected();
          afficher();
        });
    var pub = new CheckBox("Ouvrir les places restantes");
    pub.setSelected(publicMatch);
    pub.setOnAction(
        e -> {
          publicMatch = pub.isSelected();
          afficher();
        });
    var moins =
        bouton(
            "−",
            "soft",
            () -> {
              groupe--;
              afficher();
            });
    moins.setDisable(groupe <= 1);
    var plus =
        bouton(
            "+",
            "soft",
            () -> {
              groupe++;
              afficher();
            });
    plus.setDisable(groupe >= 10);
    var total = prix(app.devis(terrain, debut, option));
    var ok =
        bouton(
            "Confirmer la réservation",
            "primary",
            () -> {
              app.reserver(terrain, debut, profil, groupe, publicMatch, option);
              page = 2;
              afficher();
            });
    ok.setMaxWidth(Double.MAX_VALUE);
    ok.setDisable(!autorise);
    var resume =
        carte(
            label("Votre réservation", "section"),
            label(terrain.nom() + "   •   " + h(heure) + " – " + h(heure + 1), "strong"),
            label("Groupe, capitaine inclus", "muted"),
            row(16, moins, label(groupe + " / 10", "strong"), plus),
            pub,
            label(
                !autorise
                    ? "Sélectionnez un créneau libre."
                    : publicMatch ? places(10 - groupe) : "Match privé",
                "status"),
            opt,
            new Separator(),
            label("Total du terrain", "muted"),
            label(total, "price"),
            ok);
    resume.setPrefWidth(290);
    resume.setMinWidth(250);
    var ligne = row(14, disponibilites, resume);
    ligne.setAlignment(Pos.TOP_LEFT);
    body.getChildren().add(ligne);
  }

  private void liste(VBox body) {
    if (page == 1) {
      var f = new ComboBox<String>();
      f.getItems().add("Tous les terrains");
      for (var t : app.terrains()) f.getItems().add(t.nom());
      f.setValue(filtre);
      f.setOnAction(
          e -> {
            filtre = f.getValue();
            afficher();
          });
      body.getChildren().add(row(10, label("Terrain", "muted"), f));
    }
    int n = 0;
    for (var r : app.reservations()) {
      boolean futur = !r.annulee() && r.debut().isAfter(app.maintenant());
      boolean membre = r.concerne(profil);
      int libres = r.match().placesLibres();
      if (page == 1
          && (!futur
              || !r.match().ouvert()
              || (!filtre.equals("Tous les terrains") && !filtre.equals(r.terrain())))) continue;
      if (page == 2 && !membre) continue;
      n++;
      var action =
          row(10, label(r.terrain() + "    /    " + quand(r.debut()), "section"), espace());
      if (futur && membre) {
        boolean chef = r.capitaine().equals(profil);
        action
            .getChildren()
            .add(
                bouton(
                    chef ? "Annuler le match" : "Quitter",
                    "danger",
                    () ->
                        confirmer(
                            r.terrain() + " • " + quand(r.debut()),
                            () -> {
                              if (chef) app.annuler(r.id(), profil);
                              else app.quitter(r.id(), profil);
                            })));
      } else if (futur) {
        var b =
            bouton(
                libres == 0 ? "Complet" : "Rejoindre",
                "primary",
                () -> app.rejoindre(r.id(), profil));
        b.setDisable(libres == 0);
        action.getChildren().add(b);
      }
      var barre = new ProgressBar((10 - libres) / 10.0);
      barre.setMaxWidth(Double.MAX_VALUE);
      String etat =
          r.annulee()
              ? "Annulé"
              : !futur
                  ? "Passé"
                  : !r.match().ouvert() ? "Privé" : libres == 0 ? "Complet" : places(libres);
      body.getChildren()
          .add(
              carte(
                  action,
                  label(
                      "Capitaine : "
                          + r.capitaine()
                          + "   •   "
                          + prix(r.prix())
                          + " / terrain"
                          + (r.chasubles() ? "   •   Chasubles" : ""),
                      "muted"),
                  barre,
                  label((10 - libres) + " / 10    •    " + etat, "status"),
                  label(
                      "Groupe initial : "
                          + r.match().initial()
                          + "   •   Inscrits en plus : "
                          + (r.match().participants().isEmpty()
                              ? "aucun"
                              : String.join(", ", r.match().participants())),
                      "muted")));
    }
    if (n == 0)
      body.getChildren()
          .add(
              carte(
                  label("Aucun match à afficher.", "muted"),
                  bouton("Voir le planning", "primary", () -> aller(0))));
  }

  private BigDecimal montant(TextField t) {
    return new BigDecimal(t.getText().strip().replace(',', '.'));
  }

  private HBox tarifs(Terrain t) {
    var nom = new TextField(t == null ? "" : t.nom());
    nom.setPromptText("Nom du terrain");
    nom.setEditable(t == null);
    var jour = new TextField(t == null ? "80" : t.jour().toString());
    var soir = new TextField(t == null ? "100" : t.soir().toString());
    jour.setPrefWidth(90);
    soir.setPrefWidth(90);
    return row(
        9,
        nom,
        jour,
        soir,
        bouton(
            t == null ? "Créer" : "Enregistrer",
            "primary",
            () -> app.sauvegarder(nom.getText().strip(), montant(jour), montant(soir), t == null)));
  }

  private void gestion(VBox body) {
    var table =
        carte(
            label("Terrains et tarifs", "section"),
            label("Nom du terrain     /     Jour en DT     /     Soir dès 18 h en DT", "muted"));
    for (var t : app.terrains()) table.getChildren().add(tarifs(t));
    table.getChildren().add(tarifs(null));
    var champ = new ComboBox<Terrain>();
    champ.getItems().addAll(app.terrains());
    champ.getSelectionModel().selectFirst();
    var heures = new ComboBox<Integer>();
    for (int i = 8; i <= 22; i++) heures.getItems().add(i);
    heures.setValue(17);
    var entretien =
        carte(
            label("Entretien et réservations du jour", "section"),
            dates(),
            row(
                9,
                champ,
                heures,
                label("h", "muted"),
                bouton(
                    "Fermer",
                    "danger",
                    () ->
                        app.entretien(
                            champ.getValue().nom(), date.atTime(heures.getValue(), 0), true)),
                bouton(
                    "Rouvrir",
                    "soft",
                    () ->
                        app.entretien(
                            champ.getValue().nom(), date.atTime(heures.getValue(), 0), false))));
    for (var t : app.terrains())
      for (var d : app.fermetures(t.nom()))
        if (d.toLocalDate().equals(date))
          entretien
              .getChildren()
              .add(label(h(d.getHour()) + "   •   " + t.nom() + "   •   Entretien", "muted"));
    for (var r : app.reservations())
      if (!r.annulee() && r.debut().toLocalDate().equals(date))
        entretien
            .getChildren()
            .add(
                label(
                    h(r.debut().getHour())
                        + "   •   "
                        + r.terrain()
                        + "   •   "
                        + r.capitaine()
                        + "   •   "
                        + prix(r.prix()),
                    "strong"));
    body.getChildren().addAll(table, entretien);
  }
}

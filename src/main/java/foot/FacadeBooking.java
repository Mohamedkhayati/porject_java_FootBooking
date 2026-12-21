package foot;

import java.math.BigDecimal;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;

public final class FacadeBooking {
  private final Depot db;
  private final Clock horloge;
  private final Function<Terrain, Tarif> strategie;
  private final Set<Observateur> abonnes = new LinkedHashSet<>();

  FacadeBooking(Depot db, Clock horloge) {
    this(db, horloge, t -> new TarifHoraire(t.jour(), t.soir()));
  }

  FacadeBooking(Depot db, Clock horloge, Function<Terrain, Tarif> strategie) {
    this.db = db;
    this.horloge = horloge;
    this.strategie = strategie;
  }

  LocalDateTime maintenant() {
    return LocalDateTime.now(horloge);
  }

  void abonner(Observateur o) {
    abonnes.add(o);
  }

  void desabonner(Observateur o) {
    abonnes.remove(o);
  }

  // Les alertes persistantes font partie de la transaction. Les vues sont averties après COMMIT.
  private void executer(String message, Runnable operation) {
    db.transaction(operation);
    for (var o : List.copyOf(abonnes)) {
      try {
        o.actualiser(message);
      } catch (RuntimeException erreur) {
        erreur.printStackTrace();
      }
    }
  }

  private static void verifier(boolean ok, String message) {
    if (!ok) throw new IllegalArgumentException(message);
  }

  private static void nomValide(String nom) {
    verifier(
        !nom.isBlank() && nom.length() <= 25 && nom.equals(nom.strip()),
        "Saisissez un nom de 1 à 25 caractères.");
  }

  private static int millimes(BigDecimal v) {
    verifier(
        v.signum() > 0 && v.compareTo(new BigDecimal("9990")) <= 0 && v.scale() <= 3,
        "Tarif attendu entre 0,001 et 9 990 DT, avec trois décimales au maximum.");
    return v.movePointRight(3).intValueExact();
  }

  List<String> joueurs() {
    return db.lire("SELECT nom FROM joueur ORDER BY rowid", r -> r.getString(1));
  }

  void ajouterJoueur(String nom) {
    nomValide(nom);
    executer("Profil créé", () -> db.modifier("INSERT INTO joueur VALUES(?)", nom));
  }

  List<Terrain> terrains() {
    return db.lire(
        "SELECT * FROM terrain ORDER BY rowid",
        r ->
            new Terrain(
                r.getString(1),
                BigDecimal.valueOf(r.getInt(2), 3),
                BigDecimal.valueOf(r.getInt(3), 3)));
  }

  void sauvegarder(String nom, BigDecimal jour, BigDecimal soir, boolean nouveau) {
    nomValide(nom);
    executer(
        "Terrain enregistré",
        () -> {
          int n =
              nouveau
                  ? db.modifier(
                      "INSERT INTO terrain VALUES(?,?,?)", nom, millimes(jour), millimes(soir))
                  : db.modifier(
                      "UPDATE terrain SET jour=?,soir=? WHERE nom=?",
                      millimes(jour),
                      millimes(soir),
                      nom);
          verifier(n == 1, "Terrain introuvable.");
        });
  }

  BigDecimal devis(Terrain terrain, LocalDateTime debut, boolean option) {
    Tarif tarif = strategie.apply(terrain);
    return (option ? new AvecChasubles(tarif) : tarif).calculer(debut);
  }

  List<Reservation> reservations() {
    Map<Integer, List<String>> inscrits = new HashMap<>();
    db.lire(
        "SELECT id,nom FROM participation",
        r -> {
          inscrits.computeIfAbsent(r.getInt(1), k -> new ArrayList<>()).add(r.getString(2));
          return true;
        });
    return db.lire(
        "SELECT * FROM reservation ORDER BY debut,id",
        r ->
            new Reservation(
                r.getInt("id"),
                r.getString("terrain"),
                LocalDateTime.parse(r.getString("debut")),
                r.getString("capitaine"),
                BigDecimal.valueOf(r.getInt("prix"), 3),
                r.getBoolean("chasubles"),
                r.getBoolean("annulee"),
                new MatchFoot(
                    r.getInt("initial"),
                    r.getBoolean("ouvert"),
                    List.copyOf(inscrits.getOrDefault(r.getInt("id"), List.of())))));
  }

  List<String> alertes(String nom) {
    return db.lire(
        "SELECT message FROM alerte WHERE nom=? ORDER BY id DESC", r -> r.getString(1), nom);
  }

  private void alerter(String nom, String message) {
    db.modifier("INSERT INTO alerte(nom,message) VALUES(?,?)", nom, message);
  }

  Set<LocalDateTime> fermetures(String terrain) {
    return new HashSet<>(
        db.lire(
            "SELECT debut FROM entretien WHERE terrain=?",
            r -> LocalDateTime.parse(r.getString(1)),
            terrain));
  }

  private void libre(String terrain, LocalDateTime debut) {
    verifier(
        debut.isAfter(maintenant())
            && debut.getHour() >= 8
            && debut.getHour() <= 22
            && debut.equals(debut.withMinute(0).withSecond(0).withNano(0)),
        "Choisissez une heure pleine à venir, de 8 h à 22 h.");
    verifier(
        db.lire(
                "SELECT id FROM reservation WHERE terrain=? AND debut=? AND annulee=0",
                r -> r.getInt(1),
                terrain,
                debut.toString())
            .isEmpty(),
        "Ce créneau vient d’être réservé.");
  }

  void entretien(String terrain, LocalDateTime debut, boolean fermer) {
    executer(
        fermer ? "Entretien planifié" : "Créneau rouvert",
        () -> {
          libre(terrain, debut);
          db.modifier(
              fermer
                  ? "INSERT INTO entretien VALUES(?,?)"
                  : "DELETE FROM entretien WHERE terrain=? AND debut=?",
              terrain,
              debut.toString());
        });
  }

  private void disponible(String nom, LocalDateTime debut) {
    verifier(joueurs().contains(nom), "Profil introuvable.");
    verifier(
        reservations().stream()
            .noneMatch(r -> !r.annulee() && r.debut().equals(debut) && r.concerne(nom)),
        "Vous jouez déjà à cette heure.");
  }

  static String quand(LocalDateTime d) {
    return d.format(DateTimeFormatter.ofPattern("dd/MM/yyyy à HH:mm"));
  }

  void reserver(
      Terrain t, LocalDateTime d, String nom, int nombre, boolean ouvert, boolean option) {
    executer(
        "Réservation confirmée",
        () -> {
          libre(t.nom(), d);
          verifier(terrains().contains(t), "Le tarif a changé. Actualisez le devis.");
          verifier(!fermetures(t.nom()).contains(d), "Entretien en cours.");
          verifier(nombre >= 1 && nombre <= 10, "Effectif attendu de 1 à 10.");
          disponible(nom, d);
          db.modifier(
              "INSERT INTO reservation(terrain,debut,capitaine,prix,chasubles,initial,ouvert)"
                  + " VALUES(?,?,?,?,?,?,?)",
              t.nom(),
              d.toString(),
              nom,
              devis(t, d, option).movePointRight(3).intValueExact(),
              option,
              nombre,
              ouvert);
          alerter(nom, "Réservation confirmée • " + t.nom() + " • " + quand(d));
        });
  }

  private Reservation active(int id) {
    var r = reservations().stream().filter(a -> a.id() == id).findFirst().orElseThrow();
    verifier(!r.annulee() && r.debut().isAfter(maintenant()), "Match annulé ou déjà commencé.");
    return r;
  }

  void rejoindre(int id, String nom) {
    executer(
        "Inscription confirmée",
        () -> {
          var r = active(id);
          verifier(r.match().ouvert() && r.match().placesLibres() > 0, "Match complet ou privé.");
          disponible(nom, r.debut());
          db.modifier("INSERT INTO participation VALUES(?,?)", id, nom);
          alerter(r.capitaine(), nom + " rejoint le match du " + quand(r.debut()));
          alerter(nom, "Inscription • " + r.terrain() + " • " + quand(r.debut()));
        });
  }

  void quitter(int id, String nom) {
    executer(
        "Inscription retirée",
        () -> {
          var r = active(id);
          verifier(
              db.modifier("DELETE FROM participation WHERE id=? AND nom=?", id, nom) == 1,
              "Inscription introuvable.");
          alerter(r.capitaine(), nom + " quitte le match du " + quand(r.debut()));
        });
  }

  void annuler(int id, String nom) {
    executer(
        "Réservation annulée",
        () -> {
          var r = active(id);
          verifier(r.capitaine().equals(nom), "Seul le capitaine peut annuler.");
          db.modifier("UPDATE reservation SET annulee=1 WHERE id=?", id);
          String texte = "Match annulé • " + r.terrain() + " • " + quand(r.debut());
          alerter(nom, texte);
          r.match().participants().forEach(j -> alerter(j, texte));
        });
  }

  void demo() {
    if (!joueurs().isEmpty()) return;
    for (String n : List.of("Ayoub", "Ghalia", "Yassine", "Inès", "Malek")) ajouterJoueur(n);
    for (String n : List.of("Arena A", "Arena B", "Arena C"))
      sauvegarder(n, BigDecimal.valueOf(80), BigDecimal.valueOf(100), true);
    var demain = maintenant().toLocalDate().plusDays(1);
    reserver(terrains().get(0), demain.atTime(18, 0), "Ghalia", 8, true, false);
    reserver(terrains().get(2), demain.atTime(19, 0), "Malek", 6, true, true);
    entretien("Arena B", demain.atTime(17, 0), true);
  }
}

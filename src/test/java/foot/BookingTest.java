package foot;

import static org.junit.jupiter.api.Assertions.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

class BookingTest {
  SQLite db;
  FacadeBooking f;
  Terrain t;
  LocalDateTime debut = LocalDateTime.of(2027, 1, 16, 19, 0);
  Clock clock = Clock.fixed(debut.minusDays(1).toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
  @TempDir Path dossier;

  @BeforeEach
  void init() throws Exception {
    db = new SQLite(dossier.resolve("test.db").toString());
    f = new FacadeBooking(db, clock);
    for (String n : List.of("A", "B", "C", "D")) f.ajouterJoueur(n);
    for (String n : List.of("Nord", "Sud"))
      f.sauvegarder(n, new BigDecimal("80"), new BigDecimal("100"), true);
    t = f.terrains().getFirst();
  }

  @AfterEach
  void fermer() {
    db.close();
  }

  void reserver() {
    f.reserver(t, debut, "A", 8, true, false);
  }

  Reservation match() {
    return f.reservations().getFirst();
  }

  @Test
  void conflitEtAutreTerrain() {
    reserver();
    assertThrows(IllegalArgumentException.class, () -> f.reserver(t, debut, "B", 8, true, false));
    assertEquals(1, f.reservations().size());
    f.reserver(f.terrains().getLast(), debut, "B", 5, true, false);
    assertEquals(2, f.reservations().size());
  }

  @Test
  void prixEtOption() {
    assertEquals("80.000", f.devis(t, debut.withHour(17), false).toString());
    assertEquals("100.000", f.devis(t, debut.withHour(18), false).toString());
    for (int i = 0; i < 2; i++) assertEquals("110.000", f.devis(t, debut, true).toString());
  }

  @Test
  void autreStrategie() {
    var fixe = new FacadeBooking(db, clock, terrain -> heure -> BigDecimal.ONE);
    assertEquals(BigDecimal.valueOf(11), fixe.devis(t, debut, true));
  }

  @Test
  void capaciteEtDepart() {
    reserver();
    f.rejoindre(1, "B");
    assertThrows(IllegalArgumentException.class, () -> f.rejoindre(1, "B"));
    f.rejoindre(1, "C");
    assertEquals(0, match().match().placesLibres());
    assertThrows(IllegalArgumentException.class, () -> f.rejoindre(1, "D"));
    f.quitter(1, "B");
    assertEquals(1, match().match().placesLibres());
    f.rejoindre(1, "D");
  }

  @Test
  void annulation() {
    reserver();
    f.rejoindre(1, "B");
    assertThrows(IllegalArgumentException.class, () -> f.annuler(1, "B"));
    f.annuler(1, "A");
    for (String n : List.of("A", "B"))
      assertEquals(1, f.alertes(n).stream().filter(a -> a.contains("annulé")).count());
    assertTrue(match().annulee());
    reserver();
  }

  @Test
  void persistanceEtTarifFige() throws Exception {
    reserver();
    f.sauvegarder("Nord", BigDecimal.TEN, BigDecimal.ONE, false);
    db.close();
    db = new SQLite(dossier.resolve("test.db").toString());
    f = new FacadeBooking(db, clock);
    assertEquals("100.000", match().prix().toString());
    assertEquals(1, f.alertes("A").size());
  }

  @Test
  void debutAtteint() {
    reserver();
    f = new FacadeBooking(db, Clock.fixed(debut.toInstant(ZoneOffset.UTC), ZoneOffset.UTC));
    assertThrows(IllegalArgumentException.class, () -> f.rejoindre(1, "B"));
    assertThrows(IllegalArgumentException.class, () -> f.annuler(1, "A"));
  }

  @Test
  void fermeture() {
    f.entretien("Nord", debut, true);
    assertThrows(IllegalArgumentException.class, this::reserver);
    f.entretien("Nord", debut, false);
    reserver();
    assertThrows(IllegalArgumentException.class, () -> f.entretien("Nord", debut, true));
  }

  @Test
  void prive() {
    f.reserver(t, debut, "A", 3, false, false);
    assertThrows(IllegalArgumentException.class, () -> f.rejoindre(1, "B"));
  }

  @Test
  void horairesEtGroupe() {
    for (var d :
        List.of(debut.withHour(7), debut.withHour(23), debut.plusMinutes(15), debut.minusDays(2)))
      assertThrows(IllegalArgumentException.class, () -> f.reserver(t, d, "A", 8, true, false));
    for (int n : List.of(0, 11))
      assertThrows(IllegalArgumentException.class, () -> f.reserver(t, debut, "A", n, true, false));
    assertTrue(f.reservations().isEmpty());
  }

  @Test
  void observateur() {
    var recus = new ArrayList<String>();
    Observateur o = recus::add;
    f.abonner(o);
    reserver();
    assertThrows(IllegalArgumentException.class, this::reserver);
    f.desabonner(o);
    f.rejoindre(1, "B");
    assertEquals(1, recus.size());
  }

  @Test
  void rollback() {
    db.modifier(
        "CREATE TRIGGER panne BEFORE INSERT ON alerte BEGIN SELECT RAISE(ABORT,'test'); END");
    assertThrows(IllegalStateException.class, this::reserver);
    assertTrue(f.reservations().isEmpty());
  }

  @Test
  void simultaneite() {
    reserver();
    assertThrows(
        IllegalArgumentException.class,
        () -> f.reserver(f.terrains().getLast(), debut, "A", 3, true, false));
  }

  @Test
  void tarifObsolete() {
    f.sauvegarder("Nord", BigDecimal.ONE, BigDecimal.TEN, false);
    assertThrows(IllegalArgumentException.class, this::reserver);
  }
}

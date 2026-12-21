package foot;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

record Terrain(String nom, BigDecimal jour, BigDecimal soir) {
  @Override
  public String toString() {
    return nom;
  }
}

record MatchFoot(int initial, boolean ouvert, List<String> participants) {
  int placesLibres() {
    return 10 - initial - participants.size();
  }
}

record Reservation(
    int id,
    String terrain,
    LocalDateTime debut,
    String capitaine,
    BigDecimal prix,
    boolean chasubles,
    boolean annulee,
    MatchFoot match) {
  boolean concerne(String nom) {
    return capitaine.equals(nom) || match.participants().contains(nom);
  }
}

@FunctionalInterface
interface Observateur {
  void actualiser(String evenement);
}

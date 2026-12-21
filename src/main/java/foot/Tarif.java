package foot;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// Strategy : le tarif de base est interchangeable.
@FunctionalInterface
public interface Tarif {
  BigDecimal calculer(LocalDateTime debut);
}

record TarifHoraire(BigDecimal jour, BigDecimal soir) implements Tarif {
  public BigDecimal calculer(LocalDateTime debut) {
    return debut.getHour() >= 18 ? soir : jour;
  }
}

// Decorator : supplément forfaitaire indépendant de la stratégie choisie.
record AvecChasubles(Tarif base) implements Tarif {
  public BigDecimal calculer(LocalDateTime debut) {
    return base.calculer(debut).add(BigDecimal.TEN);
  }
}

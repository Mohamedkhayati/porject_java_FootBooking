# Diagramme de classes de la version livrée

```mermaid
classDiagram
class FootBooking {
  -String profil
  +start(Stage)
  -planning(VBox)
  -liste(VBox)
  -gestion(VBox)
}
class FacadeBooking {
  +reserver(Terrain, LocalDateTime, String, int, boolean, boolean)
  +rejoindre(int, String)
  +quitter(int, String)
  +annuler(int, String)
  +devis(Terrain, LocalDateTime, boolean) BigDecimal
  +abonner(Observateur)
  +desabonner(Observateur)
}
class Terrain {
  String nom
  BigDecimal jour
  BigDecimal soir
}
class Reservation {
  int id
  String terrain
  LocalDateTime debut
  String capitaine
  BigDecimal prix
  boolean chasubles
  boolean annulee
  +concerne(String) boolean
}
class MatchFoot {
  int initial
  boolean ouvert
  List~String~ participants
  +placesLibres() int
}
class Depot {
  <<interface>>
  +transaction(Runnable)
  +lire()
  +modifier()
}
class Observateur {
  <<interface>>
  +actualiser(String)
}
class Tarif {
  <<interface>>
  +calculer(LocalDateTime) BigDecimal
}
class AvecChasubles {
  Tarif base
}
FootBooking --> FacadeBooking
FootBooking ..> Observateur : deux abonnements
FacadeBooking --> "0..*" Observateur : publie
FacadeBooking --> Depot
Depot <|.. SQLite
FacadeBooking ..> Reservation
Terrain "1" -- "0..*" Reservation : nom
Reservation "1" *-- "1" MatchFoot
FacadeBooking ..> Tarif
Tarif <|.. TarifHoraire
Tarif <|.. AvecChasubles
AvecChasubles --> Tarif : enveloppe
```

Vue simplifiée. Les signes + signalent les opérations exposées au paquet foot. Le nom unique identifie le profil. Le capitaine compte dans l’effectif initial. La liste des participants contient uniquement les inscriptions supplémentaires.

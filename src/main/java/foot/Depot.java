package foot;

import java.sql.*;
import java.util.*;

// Point d'accès JDBC commun. Les résultats sont matérialisés avant fermeture.
interface Depot extends AutoCloseable {
  interface Lecture<T> {
    T lire(ResultSet ligne) throws SQLException;
  }

  int modifier(String requete, Object... valeurs);

  <T> List<T> lire(String requete, Lecture<T> mapper, Object... valeurs);

  void transaction(Runnable travail);

  void close();
}

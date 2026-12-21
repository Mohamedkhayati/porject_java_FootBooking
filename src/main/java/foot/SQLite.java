package foot;

import java.sql.*;
import java.util.*;

final class SQLite implements Depot {
  private final Connection db;

  SQLite(String chemin) throws SQLException {
    db = DriverManager.getConnection("jdbc:sqlite:" + chemin);
    try (var s = db.createStatement()) {
      s.execute("PRAGMA foreign_keys=ON");
      s.execute("PRAGMA busy_timeout=2500");
    }
    transaction(
        () -> {
          modifier("CREATE TABLE IF NOT EXISTS joueur(nom TEXT PRIMARY KEY COLLATE NOCASE)");
          modifier(
              "CREATE TABLE IF NOT EXISTS terrain(nom TEXT PRIMARY KEY COLLATE NOCASE,jour"
                  + " INTEGER,soir INTEGER)");
          modifier(
              "CREATE TABLE IF NOT EXISTS entretien(terrain TEXT REFERENCES terrain(nom),debut"
                  + " TEXT,PRIMARY KEY(terrain,debut))");
          modifier(
              """
CREATE TABLE IF NOT EXISTS reservation(
  id INTEGER PRIMARY KEY, terrain TEXT REFERENCES terrain(nom), debut TEXT,
  capitaine TEXT REFERENCES joueur(nom), prix INTEGER, chasubles INTEGER,
  annulee INTEGER DEFAULT 0, initial INTEGER CHECK(initial BETWEEN 1 AND 10), ouvert INTEGER)
""");
          modifier(
              "CREATE UNIQUE INDEX IF NOT EXISTS actif ON reservation(terrain,debut) WHERE"
                  + " annulee=0");
          modifier(
              "CREATE TABLE IF NOT EXISTS participation(id INTEGER REFERENCES reservation(id),nom"
                  + " TEXT REFERENCES joueur(nom),PRIMARY KEY(id,nom))");
          modifier(
              "CREATE TABLE IF NOT EXISTS alerte(id INTEGER PRIMARY KEY,nom TEXT REFERENCES"
                  + " joueur(nom),message TEXT)");
        });
  }

  private PreparedStatement preparer(String sql, Object[] args) throws SQLException {
    var s = db.prepareStatement(sql);
    for (int i = 0; i < args.length; i++) s.setObject(i + 1, args[i]);
    return s;
  }

  public int modifier(String sql, Object... args) {
    try (var s = preparer(sql, args)) {
      return s.executeUpdate();
    } catch (SQLException e) {
      throw erreur(e);
    }
  }

  public <T> List<T> lire(String sql, Lecture<T> mapper, Object... args) {
    try (var s = preparer(sql, args);
        var rs = s.executeQuery()) {
      var resultat = new ArrayList<T>();
      while (rs.next()) resultat.add(mapper.lire(rs));
      return List.copyOf(resultat);
    } catch (SQLException e) {
      throw erreur(e);
    }
  }

  public void transaction(Runnable travail) {
    modifier("BEGIN IMMEDIATE");
    try {
      travail.run();
      modifier("COMMIT");
    } catch (RuntimeException e) {
      modifier("ROLLBACK");
      throw e;
    }
  }

  private RuntimeException erreur(SQLException e) {
    return new IllegalStateException(
        e.getErrorCode() == 19
            ? "Doublon ou référence invalide. Vérifiez votre saisie."
            : "Base inaccessible. Fermez les autres instances et réessayez.",
        e);
  }

  public void close() {
    try {
      db.close();
    } catch (SQLException e) {
      throw erreur(e);
    }
  }
}

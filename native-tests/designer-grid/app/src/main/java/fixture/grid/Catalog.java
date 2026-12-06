package fixture.grid;

import de.neitzel.fx.view.ViewDependencies;
import de.neitzel.fx.view.ViewObject;
import de.neitzel.grid.GridRow;
import de.neitzel.grid.jdbc.JdbcColumn;
import de.neitzel.grid.jdbc.JdbcDialect;
import de.neitzel.grid.jdbc.JdbcGridSource;
import fixture.stock.Stock;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.h2.jdbcx.JdbcConnectionPool;

/** Owns the fixture's database and rendered-cell observation. */
public final class Catalog implements AutoCloseable {
  /** Pool used by the DataGrid query worker. */
  private final JdbcConnectionPool pool;
  /** Keeps the private in-memory catalog alive until the View closes. */
  private final Connection anchor;
  /** Owns the thread running the DataGrid SQL requests. */
  private final ExecutorService executor;
  /** Data source that maps query result columns to Records from the dependent JAR. */
  private final JdbcGridSource<Long, Stock> source;
  /** First rendered cell, or the database error preventing it from appearing. */
  private final CompletableFuture<String> rendered = new CompletableFuture<>();

  /**
   * Opens and seeds a private H2 catalog.
   *
   * @throws SQLException if H2 cannot create the fixture
   */
  public Catalog() throws SQLException {
    pool = JdbcConnectionPool.create("jdbc:h2:mem:designer_" + UUID.randomUUID(), "sa", "");
    Connection connection = null;
    try {
      connection = pool.getConnection();
      try (var sql = connection.createStatement()) {
        sql.execute("CREATE TABLE stock(id BIGINT PRIMARY KEY, name VARCHAR, department VARCHAR)");
        sql.execute("INSERT INTO stock VALUES (1, 'Fjord Lantern', 'Lighting Department')");
      }
    } catch (SQLException failure) {
      if (connection != null) {
        try {
          connection.close();
        } catch (SQLException cleanup) {
          failure.addSuppressed(cleanup);
        }
      }
      pool.dispose();
      throw failure;
    }
    anchor = connection;
    executor = Executors.newSingleThreadExecutor();
    source = new JdbcGridSource<>(pool, executor, JdbcDialect.h2(), "stock", "id",
        List.of(JdbcColumn.integer("id", "id"), JdbcColumn.text("name", "name", "name"),
            JdbcColumn.text("department", "department", "department")),
        row -> {
          var stock = new Stock(row.getLong("id"), row.getString("name"), row.getString("department"));
          return new GridRow<>(stock.id(), stock);
        }, 20, 5);
  }

  /**
   * Provides the tabular source attached to the FXML control.
   *
   * @return H2-backed query source
   */
  JdbcGridSource<Long, Stock> source() {
    return source;
  }

  /**
   * Coordinates the observation between the controller and the test launchers.
   *
   * @return future for the rendered cell text
   */
  CompletableFuture<String> rendered() {
    return rendered;
  }

  /**
   * Supplies a factory for this Catalog's Controller independently of the ViewModel's Model type.
   *
   * @return dependencies shared by the standalone launcher and the Designer worker
   */
  ViewDependencies dependencies() {
    return new ViewDependencies() {
      @Override
      public boolean isComponent(Class<?> type) {
        return false;
      }

      @Override
      public <T> Optional<T> findService(Class<T> type) {
        return Optional.empty();
      }

      @Override
      public <T> ViewObject<T> createViewObject(Class<T> type) {
        if (type != CatalogController.class) {
          throw new IllegalArgumentException("Unexpected controller " + type.getName());
        }
        var controller = new CatalogController(Catalog.this);
        return new ViewObject<>(type.cast(controller), controller::close);
      }
    };
  }

  /**
   * Stops the query worker and disposes the private H2 database.
   *
   * @throws SQLException if H2 cannot release the anchor connection
   */
  @Override
  public void close() throws SQLException {
    executor.shutdownNow();
    try {
      anchor.close();
    } finally {
      pool.dispose();
    }
  }
}

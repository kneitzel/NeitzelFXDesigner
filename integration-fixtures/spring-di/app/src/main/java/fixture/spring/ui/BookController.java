package fixture.spring.ui;

import fixture.spring.app.FixtureService;
import jakarta.annotation.PreDestroy;
import jakarta.inject.Inject;
import javafx.fxml.FXML;
import javafx.scene.control.TextField;

/** FXML controller supplied by the Spring fixture's application context. */
public final class BookController {
  /** Fixture or application service used by this view. */
  private final FixtureService service;

  /** Text field used to edit book name. */
  @FXML
  private TextField bookName;

  /**
   * Initializes book controller with service.
   *
   * @param service fixture or application service used by this view
   */
  @Inject
  public BookController(FixtureService service) {
    this.service = service;
    service.created(this);
  }

  /** Completes setup after the FXML loader has injected the controls. */
  @FXML
  private void initialize() {
    bookName.setPromptText(service.label());
    bookName.setUserData(this);
  }

  /**
   * Returns fixture or application service used by this view.
   *
   * @return fixture or application service used by this view
   */
  public FixtureService service() { return service; }

  /** Releases resources owned by the editor. */
  @PreDestroy
  public void dispose() { service.release(this); }
}

package fixture.spring.ui;

import fixture.spring.app.FixtureService;
import jakarta.annotation.PreDestroy;
import jakarta.inject.Inject;
import javafx.fxml.FXML;
import javafx.scene.control.TextField;

public final class BookController {
  private final FixtureService service;

  @FXML
  private TextField bookName;

  @Inject
  public BookController(FixtureService service) {
    this.service = service;
    service.created(this);
  }

  @FXML
  private void initialize() {
    bookName.setPromptText(service.label());
    bookName.setUserData(this);
  }

  public FixtureService service() { return service; }

  @PreDestroy
  public void dispose() { service.release(this); }
}

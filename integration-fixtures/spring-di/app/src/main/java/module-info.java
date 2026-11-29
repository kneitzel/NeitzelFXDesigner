/** Declares the application loaded by the target worker for the Spring DI integration fixture. */
module fixture.spring.app {
  requires fx;
  requires jakarta.annotation;
  requires jakarta.inject;
  requires javafx.controls;
  requires javafx.fxml;
  requires spring.beans;
  requires spring.context;

  exports fixture.spring.app;
  exports fixture.spring.model;
  exports fixture.spring.ui;

  opens fixture.spring.model to fx;
  opens fixture.spring.ui;
}

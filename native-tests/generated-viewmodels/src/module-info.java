/** Declares the named application fixture and its generated registry provider. */
module fixture.nativecheck {
  requires fx;
  requires javafx.base;
  requires static lombok;

  provides de.neitzel.fx.view.ViewModelRegistry with fixture.generated.GeneratedViewModelRegistry;

  opens fixture.components to fx;
  opens fixture.generated to fx;
  opens fixture.model to fx;
  opens fixture.nativecheck to fx;
}

package fixture.components;

@jakarta.inject.Singleton
@de.neitzel.fx.view.ViewModelClass(ReplacementViewModel.class)
public class ReplacementController {
  public String caption() {
    return "Replacement computed";
  }
}

package fixture.components;

/** Controller fixture selecting an alternative view-model implementation. */
@jakarta.inject.Singleton
@de.neitzel.fx.view.ViewModelClass(ReplacementViewModel.class)
public class ReplacementController {

  /** Creates an instance of {@code ReplacementController}. */
  public ReplacementController() {}

  /**
   * Returns {@code Replacement computed}.
   *
   * @return {@code Replacement computed}
   */
  public String caption() {
    return "Replacement computed";
  }
}

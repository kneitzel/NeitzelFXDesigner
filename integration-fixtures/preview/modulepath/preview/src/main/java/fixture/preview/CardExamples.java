package fixture.preview;

import de.neitzel.fxdesigner.preview.*;
import de.neitzel.injection.ApplicationContext;
import fixture.model.Address;

/** Supplies sample preview sessions for the card component. */
public class CardExamples implements PreviewProvider<Address, ApplicationContext> {

  /** Creates an instance of {@code CardExamples}. */
  public CardExamples() {}

  /**
   * Identifies the model type accepted by this preview contract.
   *
   * @return declared model type
   */
  public Class<Address> modelType() {
    return Address.class;
  }

  /**
   * Opens the requested fixture view or preview session.
   *
   * @param id identifier used to locate the requested entry
   * @return opened preview session
   */
  public PreviewSession<Address, ApplicationContext> open(String id) {
    var model = new Address();
    model.setStreet("Independent Card sample");
    var context = new ApplicationContext("fixture.components");
    return new PreviewSession<>() {
      public Address model() {
        return model;
      }

      public ApplicationContext context() {
        return context;
      }

      public void close() {}
    };
  }
}

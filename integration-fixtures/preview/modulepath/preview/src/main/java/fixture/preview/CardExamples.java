package fixture.preview;

import de.neitzel.fxdesigner.preview.*;
import de.neitzel.injection.ApplicationContext;
import fixture.model.Address;

public class CardExamples implements PreviewProvider<Address, ApplicationContext> {
  public Class<Address> modelType() {
    return Address.class;
  }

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

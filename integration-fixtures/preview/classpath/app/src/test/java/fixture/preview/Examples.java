package fixture.preview;

import de.neitzel.fxdesigner.preview.*;
import de.neitzel.injection.ApplicationContext;
import fixture.components.*;
import fixture.model.Person;
import java.util.concurrent.*;

public final class Examples implements PreviewProvider<Person, ApplicationContext> {
  static {
    System.setProperty("fixture.provider.initialized", "true");
  }

  public static Person person;
  public static ApplicationContext context;
  public static Greeting service;
  public static volatile CompletableFuture<Void> pending;
  public static int closes;

  public Class<Person> modelType() {
    return Person.class;
  }

  public PreviewSession<Person, ApplicationContext> open(String id) throws Exception {
    if (!javafx.application.Platform.isFxApplicationThread())
      throw new AssertionError("Provider not on FX");
    System.out.println("Application console: NFX1 is ordinary text, not a wire frame");
    person = new Person();
    person.getVisits().add(person.getHome());
    var other = new fixture.model.Address();
    other.setStreet("Second visit");
    person.getVisits().add(other);
    if (id.equals("full-empty")) {
      person.setHome(null);
      person.getVisits().clear();
    }
    context = new ApplicationContext("fixture.components");
    service = context.getComponent(Greeting.class);
    service.prefix = "configured";
    if (id.equals("factory-failure")) {
      service.close();
      throw new IllegalStateException("Factory failed after cleaning partial resources");
    }
    pending = new CompletableFuture<>();
    if (!java.util.Set.of("async", "timeout", "cancel", "readiness-failure").contains(id))
      pending.complete(null);
    return new PreviewSession<>() {
      public Person model() {
        return id.equals("wrong-model") ? null : person;
      }

      public ApplicationContext context() {
        return context;
      }

      public CompletionStage<Void> ready() {
        if (id.equals("readiness-failure"))
          return CompletableFuture.failedFuture(new IllegalStateException("Readiness failed"));
        return pending;
      }

      public void close() {
        if (!javafx.application.Platform.isFxApplicationThread())
          throw new AssertionError("Cleanup not on FX");
        closes++;
        System.out.println("Application cleanup: " + id);
        service.close();
        if (id.equals("cleanup-failure")) throw new IllegalStateException("Cleanup failure");
      }
    };
  }
}

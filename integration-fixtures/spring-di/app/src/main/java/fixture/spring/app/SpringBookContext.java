package fixture.spring.app;

import de.neitzel.fx.view.Converter;
import fixture.spring.ui.BookController;
import fixture.spring.ui.EntryCard;
import fixture.spring.ui.EntryPanel;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

/**
 * Creates and releases view objects through the Spring fixture.
 *
 * @param spring Spring context providing target-side dependencies
 * @param dependencies application dependencies available through the preview context
 */
public record SpringBookContext(AnnotationConfigApplicationContext spring, SpringViews dependencies)
    implements AutoCloseable {
  /** View beans retained for spring book context. */
  private static final Map<Class<?>, String> VIEW_BEANS = Map.of(
      BookController.class, "bookController", EntryCard.class, "entryCard", EntryPanel.class, "entryPanel");

  /**
   * Opens the requested fixture view or preview session.
   *
   * @param serviceLabel label supplied by the injected fixture service
   * @return opened spring book context
   */
  public static SpringBookContext open(String serviceLabel) {
    SpringRuntime.requireNoNeitzelDi(serviceLabel);
    var spring = new AnnotationConfigApplicationContext();
    try {
      spring.registerBean(FixtureService.class, () -> new FixtureService(serviceLabel));
      spring.registerBean(NameConverter.class);
      VIEW_BEANS.forEach((type, name) -> spring.registerBean(name, type,
          bean -> bean.setScope(ConfigurableBeanFactory.SCOPE_PROTOTYPE)));
      spring.refresh();
      return new SpringBookContext(spring,
          new SpringViews(spring.getBeanFactory(), VIEW_BEANS, Set.of(EntryCard.class, EntryPanel.class)));
    } catch (RuntimeException | Error failure) {
      spring.close();
      throw failure;
    }
  }

  /**
   * Provides the service used by the Spring-backed view objects.
   *
   * @return fixture or application service used by this view
   */
  public FixtureService service() { return spring.getBean(FixtureService.class); }

  /** {@inheritDoc} */
  @Override
  public void close() { spring.close(); }

  /** Fixture name converter used to exercise spring book context. */
  public static final class NameConverter implements Converter {

    /** Creates an instance of {@code NameConverter}. */
    public NameConverter() {}

    /** {@inheritDoc} */
    @Override
    public Object toControlValue(Object value) { return "[" + value + "]"; }

    /** {@inheritDoc} */
    @Override
    public Object toAttributeValue(Object value) { return value; }
  }
}

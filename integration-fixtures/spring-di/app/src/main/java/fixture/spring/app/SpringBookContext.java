package fixture.spring.app;

import de.neitzel.fx.view.Converter;
import fixture.spring.ui.BookController;
import fixture.spring.ui.EntryCard;
import fixture.spring.ui.EntryPanel;
import java.util.Map;
import java.util.Set;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;

public record SpringBookContext(AnnotationConfigApplicationContext spring, SpringViews dependencies)
    implements AutoCloseable {
  private static final Map<Class<?>, String> VIEW_BEANS = Map.of(
      BookController.class, "bookController", EntryCard.class, "entryCard", EntryPanel.class, "entryPanel");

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

  public FixtureService service() { return spring.getBean(FixtureService.class); }

  @Override
  public void close() { spring.close(); }

  public static final class NameConverter implements Converter {
    @Override
    public Object toControlValue(Object value) { return "[" + value + "]"; }

    @Override
    public Object toAttributeValue(Object value) { return value; }
  }
}

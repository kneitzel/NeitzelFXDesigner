package fixture.spring.app;

import de.neitzel.fx.view.ViewDependencies;
import de.neitzel.fx.view.ViewObject;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;

/**
 * Target-side setup for loading views with the Spring application context.
 *
 * @param beans bean declarations available for type or dependency discovery
 * @param viewBeans objects created for this application view
 * @param components application components selected for the view
 */
public record SpringViews(ConfigurableBeanFactory beans, Map<Class<?>, String> viewBeans,
                          Set<Class<?>> components) implements ViewDependencies {
  /**
   * Creates spring views from beans, view beans and components.
   *
   * @param beans bean declarations available for type or dependency discovery
   * @param viewBeans objects created for this application view
   * @param components application components selected for the view
   */
  public SpringViews {
    viewBeans = Map.copyOf(viewBeans);
    components = Set.copyOf(components);
  }

  /** {@inheritDoc} */
  @Override
  public boolean isComponent(Class<?> type) {
    return components.contains(type);
  }

  /** {@inheritDoc} */
  @Override
  public <T> Optional<T> findService(Class<T> type) {
    return Optional.ofNullable(beans.getBeanProvider(type).getIfAvailable());
  }

  /** {@inheritDoc} */
  @Override
  public <T> ViewObject<T> createViewObject(Class<T> type) {
    String name = viewBeans.get(type);
    if (name == null || !beans.isPrototype(name)) {
      throw new IllegalArgumentException("Expected a prototype bean for " + type.getName());
    }
    T instance = beans.getBean(name, type);
    return new ViewObject<>(instance, () -> beans.destroyBean(name, instance));
  }
}

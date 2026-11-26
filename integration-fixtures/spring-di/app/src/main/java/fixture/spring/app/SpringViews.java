package fixture.spring.app;

import de.neitzel.fx.view.ViewDependencies;
import de.neitzel.fx.view.ViewObject;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.beans.factory.config.ConfigurableBeanFactory;

public record SpringViews(ConfigurableBeanFactory beans, Map<Class<?>, String> viewBeans,
                          Set<Class<?>> components) implements ViewDependencies {
  public SpringViews {
    viewBeans = Map.copyOf(viewBeans);
    components = Set.copyOf(components);
  }

  @Override
  public boolean isComponent(Class<?> type) {
    return components.contains(type);
  }

  @Override
  public <T> Optional<T> findService(Class<T> type) {
    return Optional.ofNullable(beans.getBeanProvider(type).getIfAvailable());
  }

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

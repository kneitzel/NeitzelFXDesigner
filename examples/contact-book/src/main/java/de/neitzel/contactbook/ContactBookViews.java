package de.neitzel.contactbook;

import de.neitzel.contactbook.storage.ContactBookStorage;
import de.neitzel.contactbook.view.AddressEditor;
import de.neitzel.contactbook.view.ContactBookController;
import de.neitzel.contactbook.view.ContactDetailsController;
import de.neitzel.contactbook.view.PhoneNumberEditor;
import de.neitzel.fx.injection.NeitzelViewDependencies;
import de.neitzel.fx.view.ViewDependencies;
import de.neitzel.fx.view.ViewObject;
import de.neitzel.injection.ApplicationContext;
import java.util.Optional;
import java.util.Set;

/** Supplies the managed dependencies shared by the contact book and its previews. */
public final class ContactBookViews {
    /** FXML repeats these editor components for each contact. */
    private static final Set<Class<?>> COMPONENTS = Set.of(AddressEditor.class, PhoneNumberEditor.class);

    /** Static FXML dependency factory. */
    private ContactBookViews() {}

    /**
     * Supplies explicitly constructed objects for the application on the JVM and in a Native Image.
     *
     * @param storage contact-book persistence for the current session
     * @return dependencies for a contact book view or component
     */
    public static ViewDependencies dependencies(ContactBookStorage storage) {
        return new RuntimeDependencies(storage);
    }

    /**
     * Adds the contact editors to the services used by the preview.
     *
     * @param services context providing controllers and shared services
     * @return dependencies for a contact book view or component
     */
    public static ViewDependencies dependencies(ApplicationContext services) {
        return new NeitzelViewDependencies(services, COMPONENTS);
    }

    /**
     * Creates fresh controllers and editor components without runtime package scanning.
     *
     * @param storage contact-book persistence for the current session
     */
    private record RuntimeDependencies(ContactBookStorage storage) implements ViewDependencies {
        /** {@inheritDoc} */
        @Override
        public boolean isComponent(Class<?> type) {
            return COMPONENTS.contains(type);
        }

        /** {@inheritDoc} */
        @Override
        public <T> Optional<T> findService(Class<T> type) {
            return type == ContactBookStorage.class ? Optional.of(type.cast(storage)) : Optional.empty();
        }

        /** {@inheritDoc} */
        @Override
        public <T> ViewObject<T> createViewObject(Class<T> type) {
            if (type == ContactBookController.class) {
                var controller = new ContactBookController(storage);
                return new ViewObject<>(type.cast(controller), controller::close);
            }
            if (type == PhoneNumberEditor.class) {
                var editor = new PhoneNumberEditor();
                return new ViewObject<>(type.cast(editor), editor::close);
            }
            if (type == ContactDetailsController.class) {
                return new ViewObject<>(type.cast(new ContactDetailsController()), () -> {});
            }
            if (type == AddressEditor.class) {
                return new ViewObject<>(type.cast(new AddressEditor()), () -> {});
            }
            throw new IllegalArgumentException("Unregistered contact-book view type: " + type.getName());
        }
    }
}

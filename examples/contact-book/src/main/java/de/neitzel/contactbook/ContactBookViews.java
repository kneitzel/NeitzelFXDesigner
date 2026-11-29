package de.neitzel.contactbook;

import de.neitzel.contactbook.view.AddressEditor;
import de.neitzel.contactbook.view.PhoneNumberEditor;
import de.neitzel.fx.injection.NeitzelViewDependencies;
import de.neitzel.fx.view.ViewDependencies;
import de.neitzel.injection.ApplicationContext;
import java.util.Set;

/** Supplies the managed dependencies shared by the contact book and its previews. */
public final class ContactBookViews {
    /** FXML repeats these editor components for each contact. */
    private static final Set<Class<?>> COMPONENTS = Set.of(AddressEditor.class, PhoneNumberEditor.class);

    /** Static FXML dependency factory. */
    private ContactBookViews() {}

    /**
     * Adds the contact editors to the services used by the current view.
     *
     * @param services context providing controllers and shared services
     * @return dependencies for a contact book view or component
     */
    public static ViewDependencies dependencies(ApplicationContext services) {
        return new NeitzelViewDependencies(services, COMPONENTS);
    }
}

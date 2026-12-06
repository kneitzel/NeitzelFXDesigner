package fixture.nativecheck;

import fixture.generated.GeneratedAddressViewModel;
import fixture.model.GeneratedAddress;

/** Supplies a handwritten default with a more specific constructor for a runtime Model subtype. */
public final class CustomGeneratedAddress extends GeneratedAddressViewModel {
  /** Indicates whether selection used the constructor specifically for a temporary address. */
  private final boolean temporary;

  /**
   * Constructs the default for an ordinary address.
   *
   * @param model ordinary address being adapted
   */
  public CustomGeneratedAddress(GeneratedAddress model) {
    super(model);
    temporary = false;
  }

  /**
   * Constructs the default using the overload for an unregistered subtype.
   *
   * @param model temporary address being adapted
   */
  public CustomGeneratedAddress(TemporaryAddress model) {
    super(model);
    temporary = true;
  }

  /**
   * Reports whether the runtime selected the more specific overload.
   *
   * @return whether the constructor for the temporary address ran
   */
  public boolean usedTemporaryConstructor() {
    return temporary;
  }

  /** A runtime Model subtype that deliberately has no generated registry entry. */
  public static final class TemporaryAddress extends GeneratedAddress {
    /** Creates the temporary address used by the fixture. */
    public TemporaryAddress() {}
  }
}

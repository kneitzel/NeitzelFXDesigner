package de.neitzel.fxdesigner.preview;


/**
 * Resource-only metadata; reading this record must not initialize application classes.
 *
 * @param id identifier used to locate the requested entry
 * @param label label shown to the user
 * @param modelType declared model type
 * @param providerClass binary name of the class providing the preview session
 * @param viewResource classpath name of the view's FXML resource
 * @param componentPackage Java package used for the generated component
 */
public record ExampleDescriptor(
    String id,
    String label,
    String modelType,
    String providerClass,
    String viewResource,
    String componentPackage) {
  /**
   * Creates example descriptor from ID, label and model type.
   *
   * @param id identifier used to locate the requested entry
   * @param label label shown to the user
   * @param modelType declared model type
   * @param providerClass binary name of the class providing the preview session
   * @param viewResource classpath name of the view's FXML resource
   * @param componentPackage Java package used for the generated component
   */
  public ExampleDescriptor {
    for (String s :
        new String[] {id, label, modelType, providerClass, viewResource, componentPackage})
      if (s == null || s.isBlank() || s.length() > 4096)
        throw new IllegalArgumentException("Invalid example metadata");
    if (viewResource.startsWith("/") || viewResource.contains("..") || viewResource.contains(":"))
      throw new IllegalArgumentException("View resource must be a classloader-relative resource");
  }
}

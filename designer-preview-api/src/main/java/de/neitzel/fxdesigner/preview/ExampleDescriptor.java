package de.neitzel.fxdesigner.preview;


/** Resource-only metadata; reading this record must not initialize application classes. */
public record ExampleDescriptor(
    String id,
    String label,
    String modelType,
    String providerClass,
    String viewResource,
    String componentPackage) {
  public ExampleDescriptor {
    for (String s :
        new String[] {id, label, modelType, providerClass, viewResource, componentPackage})
      if (s == null || s.isBlank() || s.length() > 4096)
        throw new IllegalArgumentException("Invalid example metadata");
    if (viewResource.startsWith("/") || viewResource.contains("..") || viewResource.contains(":"))
      throw new IllegalArgumentException("View resource must be a classloader-relative resource");
  }
}

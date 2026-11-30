package de.neitzel.fxdesigner.host;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;

/** Shared process executor used by both adapters; host output is supplied explicitly. */
public final class ProcessBuilds implements HostServices.Builds {

  /** Creates an instance of {@code ProcessBuilds}. */
  public ProcessBuilds() {}

  /** {@inheritDoc} */
  @Override
  public HostServices.BuildRun start(
      HostServices.BuildRequest request, Consumer<HostServices.BuildOutput> output)
      throws IOException {
    var builder = new ProcessBuilder(request.command()).directory(request.directory().toFile());
    builder.environment().putAll(request.environment());
    var process = builder.start();
    var cancelled = new AtomicBoolean();
    var completion = new CompletableFuture<HostServices.BuildResult>();
    var out = pump(process.getInputStream(), false, output);
    var err = pump(process.getErrorStream(), true, output);
    Thread.ofVirtual()
        .start(
            () -> {
              try {
                int exit = process.waitFor();
                out.join();
                err.join();
                completion.complete(new HostServices.BuildResult(exit, cancelled.get()));
              } catch (Exception e) {
                completion.completeExceptionally(e);
              }
            });
    return new HostServices.BuildRun() {
      public CompletionStage<HostServices.BuildResult> completion() {
        return completion;
      }

      public void cancel() {
        if (!process.isAlive()) return;
        cancelled.set(true);
        var descendants = process.descendants().toList();
        descendants.forEach(ProcessHandle::destroy);
        process.destroy();
        Thread.ofVirtual()
            .start(
                () -> {
                  try {
                    if (!process.waitFor(2, TimeUnit.SECONDS)) process.destroyForcibly();
                    descendants.stream()
                        .filter(ProcessHandle::isAlive)
                        .forEach(ProcessHandle::destroyForcibly);
                  } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    process.destroyForcibly();
                  }
                });
      }
    };
  }

  /**
   * Forwards one child-process stream to the host build output.
   *
   * @param stream stream used to transfer the encoded content
   * @param stderr whether stderr applies
   * @param output destination for the operation's output
   * @return thread produced by the process builds operation
   */
  private static Thread pump(
      InputStream stream, boolean stderr, Consumer<HostServices.BuildOutput> output) {
    return Thread.ofVirtual()
        .start(
            () -> {
              try (var reader =
                  new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                for (String line; (line = reader.readLine()) != null; ) {
                  try {
                    output.accept(new HostServices.BuildOutput(stderr, line));
                  } catch (RuntimeException ignored) {
                    /* A UI callback cannot stop draining the process pipe. */
                  }
                }
              } catch (IOException ignored) {
                /* Process cancellation may close the pipe. */
              }
            });
  }
}

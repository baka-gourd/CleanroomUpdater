package cc.nptr.cleanroomupdater.net;

import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;

public interface HttpSource {
    Response open() throws IOException;

    class Response implements Closeable {
        private final InputStream input;
        private final long contentLength;

        public Response(InputStream input, long contentLength) {
            this.input = input;
            this.contentLength = contentLength;
        }

        public InputStream input() { return input; }
        public long contentLength() { return contentLength; }
        @Override public void close() throws IOException { input.close(); }
    }
}

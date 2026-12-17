// From Waypointer by ethanrjs (GPL-3.0), https://github.com/ethanrjs/waypointer
// Copied to read and write its route codes. The package name is changed
package bluesskyblockclues.client.waypointer.codec;

import java.io.IOException;

final class V10ProfileLimitException extends IOException {
    V10ProfileLimitException(String message) {
        super(message);
    }
}

package com.doesaegim.studyfolder.trash;

import java.io.IOException;
import java.nio.file.Path;

/** 파일을 휴지통으로 보낸다. 영구 삭제로 대신하지 않는다. 보내지 못하면 IOException. */
public interface FileTrash {

    void moveToTrash(Path file) throws IOException;

    /**
     * 그 파일이 있는 드라이브가 내장 디스크가 아니어서(네트워크, USB 등) 휴지통을 믿을 수 없을 때.
     * Windows는 휴지통이 없는 드라이브에서 묻지 않고 영구 삭제하므로, 이런 드라이브에서는 아예 보내지 않는다.
     */
    class NoRecycleBinException extends IOException {
        public NoRecycleBinException(String message) {
            super(message);
        }
    }
}

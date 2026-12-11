package org.example.demo.util;

import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 把磁盘上的一个文件包装成 {@link MultipartFile}。
 * <p>
 * 为什么需要它：已有的上传链路（解析 → 哈希去重 → 落库 → 切块）只认 MultipartFile，
 * 而「导入服务器目录」是直接读本地文件。为了不在导入流程里复制一遍解析逻辑，
 * 把文件读进内存包一层，两条入口走同一套代码，以后改解析规则不会漏掉批量导入。
 * <p>
 * 只支持读：批量导入是单向的，不需要 transferTo 之类的写操作。
 */
public class ByteArrayMultipartFile implements MultipartFile {

    private final String name;
    private final String originalFilename;
    private final byte[] content;

    public ByteArrayMultipartFile(String name, String originalFilename, byte[] content) {
        this.name = name;
        this.originalFilename = originalFilename;
        this.content = content == null ? new byte[0] : content;
    }

    public static ByteArrayMultipartFile of(Path path) throws IOException {
        return new ByteArrayMultipartFile(
                "file",
                path.getFileName().toString(),
                Files.readAllBytes(path));
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String getOriginalFilename() {
        return originalFilename;
    }

    @Override
    public String getContentType() {
        return null;
    }

    @Override
    public boolean isEmpty() {
        return content.length == 0;
    }

    @Override
    public long getSize() {
        return content.length;
    }

    @Override
    public byte[] getBytes() {
        return content;
    }

    @Override
    public InputStream getInputStream() {
        return new ByteArrayInputStream(content);
    }

    @Override
    public void transferTo(File dest) throws IOException {
        throw new UnsupportedOperationException("批量导入只读，不支持写出");
    }
}

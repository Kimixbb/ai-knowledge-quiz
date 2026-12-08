package com.knowpoint.common.file;

import com.knowpoint.common.exception.BizException;
import com.knowpoint.common.result.Result;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 头像上传与读取。
 * 文件落在本地磁盘（默认 ./data/upload/avatar），数据库只存 URL。
 */
@RestController
@RequestMapping("/api/v1/files")
public class FileController {

    private static final Pattern AVATAR_NAME = Pattern.compile("^[a-f0-9]{32}\\.(png|jpg|webp|gif)$");
    private static final long MAX_AVATAR_SIZE = 2 * 1024 * 1024L;

    @Value("${knowpoint.upload.dir:./data/upload}")
    private String uploadDir;

    @PostMapping("/avatar")
    public Result<Map<String, String>> uploadAvatar(@RequestParam("file") MultipartFile file) throws IOException {
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择一张图片");
        }
        if (file.getSize() > MAX_AVATAR_SIZE) {
            throw new BizException("头像不能超过 2MB，建议先压缩");
        }
        String contentType = file.getContentType() == null ? "" : file.getContentType().toLowerCase();
        String ext = switch (contentType) {
            case "image/png" -> "png";
            case "image/jpeg", "image/jpg" -> "jpg";
            case "image/webp" -> "webp";
            case "image/gif" -> "gif";
            default -> throw new BizException("只支持 PNG / JPG / WEBP / GIF 格式的图片");
        };

        Path dir = avatarDir();
        Files.createDirectories(dir);
        String name = UUID.randomUUID().toString().replace("-", "") + "." + ext;
        file.transferTo(dir.resolve(name).toFile());

        return Result.ok(Map.of("url", "/api/v1/files/avatar/" + name, "size", String.valueOf(file.getSize())));
    }

    @GetMapping("/avatar/{name}")
    public ResponseEntity<byte[]> avatar(@PathVariable String name) throws IOException {
        if (!AVATAR_NAME.matcher(name).matches()) {
            return ResponseEntity.notFound().build();
        }
        Path dir = avatarDir();
        Path target = dir.resolve(name).normalize();
        if (!target.startsWith(dir) || !Files.exists(target)) {
            return ResponseEntity.notFound().build();
        }
        MediaType type = name.endsWith(".png") ? MediaType.IMAGE_PNG
                : name.endsWith(".webp") ? MediaType.parseMediaType("image/webp")
                : name.endsWith(".gif") ? MediaType.IMAGE_GIF
                : MediaType.IMAGE_JPEG;
        return ResponseEntity.ok()
                .contentType(type)
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePublic())
                .body(Files.readAllBytes(target));
    }

    private Path avatarDir() {
        return Paths.get(uploadDir, "avatar").toAbsolutePath().normalize();
    }
}

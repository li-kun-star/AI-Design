package com.aidesign.workspace;

import com.aidesign.common.storage.StorageService;
import com.aidesign.support.IntegrationTestSupport;
import com.aidesign.user.User;
import com.aidesign.work.TextCategory;
import com.aidesign.work.WorkType;
import com.aidesign.work.dto.ExportWorkRequest;
import com.aidesign.work.dto.WorkDto;
import com.aidesign.workspace.dto.CreativeSessionDetail;
import com.aidesign.workspace.dto.CreativeSessionSummary;
import com.aidesign.workspace.dto.SessionArtifactDto;
import com.aidesign.workspace.dto.SessionAttachmentDto;
import com.aidesign.workspace.dto.WorkspaceRequests.CreateSessionRequest;
import com.aidesign.workspace.dto.WorkspaceRequests.EnableCollabRequest;
import com.aidesign.workspace.dto.WorkspaceRequests.SaveArtifactToWorkRequest;
import com.aidesign.workspace.dto.WorkspaceRequests.UpdateTextArtifactRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

class WorkspaceSessionApiTest extends IntegrationTestSupport {

    @Autowired
    private SessionArtifactRepository artifactRepository;

    @Autowired
    private StorageService storageService;

    @Test
    void sessionLifecycleCollabPermissionsAndArtifactSaveOwnership() throws Exception {
        User owner = createUser("ws_owner", 20);
        User member = createUser("ws_member", 20);

        HttpHeaders ownerHeaders = authHeaders(owner);
        HttpHeaders memberHeaders = authHeaders(member);

        // 1. Create solo session
        ResponseEntity<CreativeSessionSummary> createdResp = restTemplate.exchange(
                url("/api/sessions"),
                HttpMethod.POST,
                new HttpEntity<>(new CreateSessionRequest("海报与文案共创", SessionPreset.GENERAL), ownerHeaders),
                CreativeSessionSummary.class
        );
        assertThat(createdResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        CreativeSessionSummary session = createdResp.getBody();
        assertThat(session).isNotNull();
        assertThat(session.collabEnabled()).isFalse();
        assertThat(session.roomCode()).isNull();

        // 2. Non-owner cannot view private solo session
        ResponseEntity<String> denied = restTemplate.exchange(
                url("/api/sessions/" + session.id()),
                HttpMethod.GET,
                new HttpEntity<>(memberHeaders),
                String.class
        );
        assertThat(denied.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // 3. Upload valid PNG attachment (and reject invalid MIME)
        byte[] samplePng = tinyPng(Color.CYAN);
        ResponseEntity<SessionAttachmentDto> attResp = uploadMultipart(
                "/api/sessions/" + session.id() + "/attachments",
                "sample.png",
                MediaType.IMAGE_PNG,
                samplePng,
                "sourceType",
                "UPLOAD",
                ownerHeaders,
                SessionAttachmentDto.class
        );
        assertThat(attResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(attResp.getBody()).isNotNull();
        assertThat(attResp.getBody().attachmentKey()).startsWith("img_");

        ResponseEntity<String> badUpload = uploadMultipart(
                "/api/sessions/" + session.id() + "/attachments",
                "bad.txt",
                MediaType.TEXT_PLAIN,
                "not-an-image".getBytes(),
                "sourceType",
                "UPLOAD",
                ownerHeaders,
                String.class
        );
        assertThat(badUpload.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        // 4. Enable collab & member joins via room code
        ResponseEntity<CreativeSessionSummary> collabResp = restTemplate.exchange(
                url("/api/sessions/" + session.id() + "/collab/enable"),
                HttpMethod.POST,
                new HttpEntity<>(new EnableCollabRequest(4), ownerHeaders),
                CreativeSessionSummary.class
        );
        assertThat(collabResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        String roomCode = collabResp.getBody().roomCode();
        assertThat(roomCode).hasSize(8);

        ResponseEntity<CreativeSessionDetail> joinResp = restTemplate.exchange(
                url("/api/sessions/join/" + roomCode),
                HttpMethod.GET,
                new HttpEntity<>(memberHeaders),
                CreativeSessionDetail.class
        );
        assertThat(joinResp.getStatusCode()).isEqualTo(HttpStatus.OK);

        // 5. Create image & text artifacts, test edit, export, and per-saver ownership
        String imgUrl = storageService.storeBytes(samplePng, "generated", "png");
        SessionArtifact imgArt = new SessionArtifact();
        imgArt.setSessionId(session.id());
        imgArt.setVersionNo(1);
        imgArt.setArtifactType(ArtifactType.IMAGE);
        imgArt.setTitle("霓虹海报 v1");
        imgArt.setImageUrl(imgUrl);
        imgArt.setCreatedByUserId(owner.getId());
        imgArt = artifactRepository.save(imgArt);

        SessionArtifact textArt = new SessionArtifact();
        textArt.setSessionId(session.id());
        textArt.setVersionNo(2);
        textArt.setArtifactType(ArtifactType.TEXT);
        textArt.setTitle("小红书文案 v2");
        textArt.setTextCategory(TextCategory.COPYWRITING);
        textArt.setTextContent("原始文案内容");
        textArt.setKeywords("霓虹,海报");
        textArt.setCreatedByUserId(owner.getId());
        textArt = artifactRepository.save(textArt);

        // Inline edit text artifact
        ResponseEntity<SessionArtifactDto> editedResp = restTemplate.exchange(
                url("/api/sessions/" + session.id() + "/artifacts/" + textArt.getId()),
                HttpMethod.PATCH,
                new HttpEntity<>(new UpdateTextArtifactRequest("小红书文案 v2 精修", "精修后的文案正文"), memberHeaders),
                SessionArtifactDto.class
        );
        assertThat(editedResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(editedResp.getBody().textContent()).isEqualTo("精修后的文案正文");

        // Export image artifact as 9:16 wallpaper PNG
        ResponseEntity<byte[]> exportResp = restTemplate.exchange(
                url("/api/sessions/" + session.id() + "/artifacts/" + imgArt.getId() + "/export"),
                HttpMethod.POST,
                new HttpEntity<>(new ExportWorkRequest(com.aidesign.work.ExportPreset.WALLPAPER_9_16, null), memberHeaders),
                byte[].class
        );
        assertThat(exportResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(exportResp.getBody()).isNotEmpty();

        // Member saves image artifact to personal works -> owned by member!
        ResponseEntity<WorkDto> memberSavedWork = restTemplate.exchange(
                url("/api/sessions/" + session.id() + "/artifacts/" + imgArt.getId() + "/save-work"),
                HttpMethod.POST,
                new HttpEntity<>(new SaveArtifactToWorkRequest("成员收藏的海报", null), memberHeaders),
                WorkDto.class
        );
        assertThat(memberSavedWork.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(memberSavedWork.getBody().userId()).isEqualTo(member.getId());
        assertThat(memberSavedWork.getBody().workType()).isEqualTo(WorkType.STYLE_IMAGE);

        // 6. Non-owner cannot close collaboration
        ResponseEntity<String> memberClose = restTemplate.exchange(
                url("/api/sessions/" + session.id() + "/collab/close"),
                HttpMethod.POST,
                new HttpEntity<>(memberHeaders),
                String.class
        );
        assertThat(memberClose.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);

        // 7. Owner closes collaboration -> room closed for member, owner still retains access
        ResponseEntity<CreativeSessionSummary> ownerClose = restTemplate.exchange(
                url("/api/sessions/" + session.id() + "/collab/close"),
                HttpMethod.POST,
                new HttpEntity<>(ownerHeaders),
                CreativeSessionSummary.class
        );
        assertThat(ownerClose.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(ownerClose.getBody().collabEnabled()).isFalse();

        ResponseEntity<String> joinAfterClose = restTemplate.exchange(
                url("/api/sessions/join/" + roomCode),
                HttpMethod.GET,
                new HttpEntity<>(memberHeaders),
                String.class
        );
        assertThat(joinAfterClose.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        ResponseEntity<CreativeSessionDetail> ownerStillReads = restTemplate.exchange(
                url("/api/sessions/" + session.id()),
                HttpMethod.GET,
                new HttpEntity<>(ownerHeaders),
                CreativeSessionDetail.class
        );
        assertThat(ownerStillReads.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(ownerStillReads.getBody().artifacts()).hasSize(2);
    }

    private <T> ResponseEntity<T> uploadMultipart(
            String path,
            String filename,
            MediaType mediaType,
            byte[] content,
            String extraFieldName,
            String extraFieldValue,
            HttpHeaders baseHeaders,
            Class<T> responseType) {
        HttpHeaders headers = new HttpHeaders();
        headers.putAll(baseHeaders);
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);

        HttpHeaders fileHeaders = new HttpHeaders();
        fileHeaders.setContentType(mediaType);
        ByteArrayResource resource = new ByteArrayResource(content) {
            @Override
            public String getFilename() {
                return filename;
            }
        };

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("image", new HttpEntity<>(resource, fileHeaders));
        body.add(extraFieldName, extraFieldValue);

        return restTemplate.exchange(url(path), HttpMethod.POST, new HttpEntity<>(body, headers), responseType);
    }

    private HttpHeaders authHeaders(User user) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(userToken(user));
        return headers;
    }

    private byte[] tinyPng(Color color) throws IOException {
        BufferedImage img = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                img.setRGB(x, y, color.getRGB());
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }
}

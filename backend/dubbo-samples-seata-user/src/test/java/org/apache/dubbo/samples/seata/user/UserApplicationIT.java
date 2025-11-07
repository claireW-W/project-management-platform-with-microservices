package org.apache.dubbo.samples.seata.user;

import org.apache.dubbo.samples.seata.api.service.UserService;
import org.apache.dubbo.samples.seata.api.dto.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
public class UserApplicationIT {
    
    @Autowired
    private UserService userService;
    
    private final RestTemplate restTemplate;
    private final String USER_API_BASE_URL = "http://localhost:8081/api/users";
    private final String PROJECT_API_BASE_URL = "http://localhost:8082/api/projects";
    
    private Integer ownerUserId;
    private Integer member1UserId;
    private Integer member2UserId;
    private Integer projectId;

    public UserApplicationIT() {
        this.restTemplate = new RestTemplateBuilder().build();
    }

    @BeforeEach
    void setUp() {
        // Create test users
        UserCreateBody ownerUser = new UserCreateBody();
        ownerUser.setUsername("test_owner");
        ownerUser.setEmail("owner@test.com");
        ownerUser.setPasswordHash("test123");

        UserCreateBody member1User = new UserCreateBody();
        member1User.setUsername("test_member1");
        member1User.setEmail("member1@test.com");
        member1User.setPasswordHash("test123");

        UserCreateBody member2User = new UserCreateBody();
        member2User.setUsername("test_member2");
        member2User.setEmail("member2@test.com");
        member2User.setPasswordHash("test123");

        ResponseEntity<UserDTO> ownerResponse = restTemplate.postForEntity(
            USER_API_BASE_URL,
            ownerUser,
            UserDTO.class
        );
        ownerUserId = ownerResponse.getBody().getId();

        ResponseEntity<UserDTO> member1Response = restTemplate.postForEntity(
            USER_API_BASE_URL,
            member1User,
            UserDTO.class
        );
        member1UserId = member1Response.getBody().getId();

        ResponseEntity<UserDTO> member2Response = restTemplate.postForEntity(
            USER_API_BASE_URL,
            member2User,
            UserDTO.class
        );
        member2UserId = member2Response.getBody().getId();
        
        // Create test project
        ProjectCreateBody projectCreateBody = new ProjectCreateBody();
        projectCreateBody.setName("Test Project");
        projectCreateBody.setDescription("Test Project Description");
        
        ResponseEntity<ProjectDTO> projectResponse = restTemplate.postForEntity(
            PROJECT_API_BASE_URL + "/{ownerId}",
            projectCreateBody,
            ProjectDTO.class,
            ownerUserId
        );
        
        projectId = projectResponse.getBody().getId();
        
        // Add two members
        restTemplate.postForEntity(
            PROJECT_API_BASE_URL + "/{ownerId}/{projectId}/members/{newUserId}",
            null,
            ProjectDTO.class,
            ownerUserId,
            projectId,
            member1UserId
        );
        
        restTemplate.postForEntity(
            PROJECT_API_BASE_URL + "/{ownerId}/{projectId}/members/{newUserId}",
            null,
            ProjectDTO.class,
            ownerUserId,
            projectId,
            member2UserId
        );
    }

    @AfterEach
    void tearDown() {
        // Delete project
        if (projectId != null) {
            try {
                // First get project info to determine current owner
                ResponseEntity<ProjectDTO> projectResponse = restTemplate.getForEntity(
                    PROJECT_API_BASE_URL + "/{memberId}/{projectId}",
                    ProjectDTO.class,
                    member1UserId, // Use member1 to query as it's the earliest joined member
                    projectId
                );
                
                // Delete project using current owner
                Integer currentOwnerId = projectResponse.getBody().getOwnerId();
                restTemplate.delete(
                    PROJECT_API_BASE_URL + "/{ownerId}/{projectId}",
                    currentOwnerId,
                    projectId
                );
            } catch (Exception e) {
                // If getting project info fails, try to delete using original owner
                if (ownerUserId != null) {
                    restTemplate.delete(
                        PROJECT_API_BASE_URL + "/{ownerId}/{projectId}",
                        ownerUserId,
                        projectId
                    );
                }
            }
        }

        // Delete users
        if (member2UserId != null) {
            restTemplate.delete(USER_API_BASE_URL + "/{id}/force", member2UserId);
        }
        if (member1UserId != null) {
            restTemplate.delete(USER_API_BASE_URL + "/{id}/force", member1UserId);
        }
        if (ownerUserId != null) {
            restTemplate.delete(USER_API_BASE_URL + "/{id}/force", ownerUserId);
        }
    }

    @Test
    void testUserDeletionScenario() {
        // 1. Try to delete project owner normally (should fail)
        HttpClientErrorException exception = assertThrows(HttpClientErrorException.Forbidden.class, () -> {
            restTemplate.delete(USER_API_BASE_URL + "/{id}", ownerUserId);
        });
        assertTrue(exception.getResponseBodyAsString().contains("Cannot delete user who owns projects"));

        // 2. Get project member info before deletion
        List<Map<String, Object>> beforeDeleteMembers = restTemplate.getForObject(
            PROJECT_API_BASE_URL + "/{memberId}/{projectId}/members",
            List.class,
            member1UserId,
            projectId
        );
        
        assertEquals(3, beforeDeleteMembers.size());
        assertTrue(beforeDeleteMembers.stream()
            .anyMatch(m -> m.get("userId").equals(ownerUserId) && !(Boolean)m.get("deleted")));

        // 3. Force delete project owner
        restTemplate.delete(USER_API_BASE_URL + "/{id}/force", ownerUserId);

        // 4. Verify project still exists but ownership transferred to earliest joined member
        ResponseEntity<ProjectDTO> afterDeleteProject = restTemplate.getForEntity(
            PROJECT_API_BASE_URL + "/{memberId}/{projectId}",
            ProjectDTO.class,
            member1UserId,
            projectId
        );
        
        ProjectDTO updatedProject = afterDeleteProject.getBody();
        assertEquals(member1UserId, updatedProject.getOwnerId());
        
        // 5. Verify original owner is marked as deleted in member list
        List<Map<String, Object>> afterDeleteMembers = restTemplate.getForObject(
            PROJECT_API_BASE_URL + "/{memberId}/{projectId}/members",
            List.class,
            member1UserId,
            projectId
        );
        
        assertEquals(3, afterDeleteMembers.size());  // Total member count should remain unchanged
        assertTrue(afterDeleteMembers.stream()
            .anyMatch(m -> m.get("userId").equals(ownerUserId) && (Boolean)m.get("deleted")));

        // 6. Verify deleted user info can no longer be retrieved
        HttpClientErrorException userNotFoundException = assertThrows(HttpClientErrorException.NotFound.class, () -> {
            restTemplate.getForEntity(
                USER_API_BASE_URL + "/{id}",
                UserDTO.class,
                ownerUserId
            );
        });
        assertTrue(userNotFoundException.getResponseBodyAsString().contains("User not found"));
        
        // Set to null to avoid duplicate deletion in tearDown
        ownerUserId = null;
    }

    @Test
    void testNormalMemberDeletion() {
        // 1. Get member info before deletion
        List<Map<String, Object>> beforeDeleteMembers = restTemplate.getForObject(
            PROJECT_API_BASE_URL + "/{memberId}/{projectId}/members",
            List.class,
            ownerUserId,
            projectId
        );
        
        assertEquals(3, beforeDeleteMembers.size());
        assertTrue(beforeDeleteMembers.stream()
            .anyMatch(m -> m.get("userId").equals(member2UserId) && !(Boolean)m.get("deleted")));

        // 2. Test deleting normal member
        restTemplate.delete(USER_API_BASE_URL + "/{id}", member2UserId);

        // 3. Verify project ownership has not changed
        ResponseEntity<ProjectDTO> projectResponse = restTemplate.getForEntity(
            PROJECT_API_BASE_URL + "/{memberId}/{projectId}",
            ProjectDTO.class,
            member1UserId,
            projectId
        );
        
        assertEquals(ownerUserId, projectResponse.getBody().getOwnerId());
        
        // 4. Verify member has been marked as deleted
        List<Map<String, Object>> afterDeleteMembers = restTemplate.getForObject(
            PROJECT_API_BASE_URL + "/{memberId}/{projectId}/members",
            List.class,
            ownerUserId,
            projectId
        );
        
        assertEquals(3, afterDeleteMembers.size());  // Total member count should remain unchanged
        assertTrue(afterDeleteMembers.stream()
            .anyMatch(m -> m.get("userId").equals(member2UserId) && (Boolean)m.get("deleted")));

        // 5. Verify deleted user info can no longer be retrieved
        HttpClientErrorException userNotFoundException = assertThrows(HttpClientErrorException.NotFound.class, () -> {
            restTemplate.getForEntity(
                USER_API_BASE_URL + "/{id}",
                UserDTO.class,
                member2UserId
            );
        });
        assertTrue(userNotFoundException.getResponseBodyAsString().contains("User not found"));
        
        // Set to null to avoid duplicate deletion in tearDown
        member2UserId = null;
    }

    @Test
    void testForceDeleteOwnerRollback() {
        // 1. Verify initial state
        UserDTO ownerUserBefore = userService.getUserById(ownerUserId);
        assertNotNull(ownerUserBefore);
        
        // Check project ownership using REST API
        ResponseEntity<ProjectDTO> projectResponse = restTemplate.getForEntity(
            PROJECT_API_BASE_URL + "/{memberId}/{projectId}",
            ProjectDTO.class,
            ownerUserId,
            projectId
        );
        assertEquals(ownerUserId, projectResponse.getBody().getOwnerId());
        
        // 2. Try to delete owner, this will trigger rollback
        RuntimeException exception = assertThrows(RuntimeException.class, () -> {
            userService.deleteUserRollback(ownerUserId);
        });
        assertTrue(exception.getMessage().contains("Simulated error for testing rollback"));
        
        // 3. Verify all data should remain unchanged due to transaction rollback
        UserDTO ownerUserAfter = userService.getUserById(ownerUserId);
        assertNotNull(ownerUserAfter);
        assertEquals(ownerUserBefore.getId(), ownerUserAfter.getId());
        assertEquals(ownerUserBefore.getName(), ownerUserAfter.getName());
        
        // Verify project ownership has not changed
        ResponseEntity<ProjectDTO> afterProjectResponse = restTemplate.getForEntity(
            PROJECT_API_BASE_URL + "/{memberId}/{projectId}",
            ProjectDTO.class,
            ownerUserId,
            projectId
        );
        assertEquals(ownerUserId, afterProjectResponse.getBody().getOwnerId());
        
        // Verify project member relationships have not changed
        List<Map<String, Object>> membersAfter = restTemplate.getForObject(
            PROJECT_API_BASE_URL + "/{memberId}/{projectId}/members",
            List.class,
            ownerUserId,
            projectId
        );
        assertEquals(3, membersAfter.size());  // Should still be 3 members
        assertFalse(membersAfter.stream()
            .anyMatch(m -> m.get("userId").equals(ownerUserId) && (Boolean) m.get("deleted")));  // Owner should not be marked as deleted
    }
} 
package org.apache.dubbo.samples.seata.project;

import org.apache.dubbo.samples.seata.api.service.ProjectService;
import org.apache.dubbo.samples.seata.api.dto.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
public class ProjectApplicationIT {
    
    private final RestTemplate restTemplate;
    private final String USER_API_BASE_URL = "http://localhost:8081/api/users";

    @Autowired
    private ProjectService projectService;

    private Integer ownerUserId;
    private Integer memberUserId;
    private String ownerEmail;
    private String memberEmail;

    public ProjectApplicationIT() {
        this.restTemplate = new RestTemplateBuilder().build();
    }

    @BeforeEach
    void setUp() {
        // Create two test users via REST API
        UserCreateBody ownerUser = new UserCreateBody();
        ownerUser.setUsername("test_owner");
        ownerUser.setEmail("owner@test.com");
        ownerUser.setPasswordHash("test123");

        UserCreateBody memberUser = new UserCreateBody();
        memberUser.setUsername("test_member");
        memberUser.setEmail("member@test.com");
        memberUser.setPasswordHash("test123");

        ResponseEntity<UserDTO> ownerResponse = restTemplate.postForEntity(
            USER_API_BASE_URL,
            ownerUser,
            UserDTO.class
        );
        
        ResponseEntity<UserDTO> memberResponse = restTemplate.postForEntity(
            USER_API_BASE_URL,
            memberUser,
            UserDTO.class
        );

        ownerUserId = ownerResponse.getBody().getId();
        memberUserId = memberResponse.getBody().getId();
        ownerEmail = ownerResponse.getBody().getEmail();
        memberEmail = memberResponse.getBody().getEmail();
    }

    @AfterEach
    void tearDown() {
        // Clean up created test users
        if (ownerUserId != null) {
            restTemplate.delete(USER_API_BASE_URL + "/{id}/force", ownerUserId);
        }
        if (memberUserId != null) {
            restTemplate.delete(USER_API_BASE_URL + "/{id}/force", memberUserId);
        }
    }

    @Test
    @Transactional
    void testProjectLifecycle() {
        // 1. Test project creation
        ProjectCreateBody createBody = new ProjectCreateBody();
        createBody.setName("Test Project");
        createBody.setDescription("Test Description");
        
        ProjectDTO createdProject = projectService.createProject(ownerEmail, createBody);
        
        assertNotNull(createdProject);
        assertEquals("Test Project", createdProject.getName());
        assertEquals("Test Description", createdProject.getDescription());
        assertEquals(ownerUserId, createdProject.getOwnerId());
        
        // 2. Test adding member
        ProjectDTO projectWithNewMember = projectService.addMember(
            ownerEmail, 
            createdProject.getId(), 
            memberUserId
        );
        
        assertNotNull(projectWithNewMember);
        assertTrue(projectWithNewMember.getMembers().stream()
            .anyMatch(member -> member.getUserId().equals(memberUserId)));
            
        // 3. Test member updating project
        ProjectUpdateBody updateBody = new ProjectUpdateBody();
        updateBody.setName("Updated Project");
        updateBody.setDescription("Updated Description");
        
        ProjectDTO updatedProject = projectService.updateProject(
            memberEmail,
            createdProject.getId(),
            updateBody
        );
        
        assertNotNull(updatedProject);
        assertEquals("Updated Project", updatedProject.getName());
        assertEquals("Updated Description", updatedProject.getDescription());
    }

    @Test
    @Transactional
    void testProjectAccessControl() {
        // 1. Create test project
        ProjectCreateBody createBody = new ProjectCreateBody();
        createBody.setName("Access Control Test");
        ProjectDTO project = projectService.createProject(ownerEmail, createBody);

        // 2. Test that non-members cannot update project
        ProjectUpdateBody updateBody = new ProjectUpdateBody();
        updateBody.setName("Unauthorized Update");

        assertThrows(RuntimeException.class, () ->
            projectService.updateProject(memberEmail, project.getId(), updateBody)
        );

        // 3. Test that non-owner cannot add members
        assertThrows(RuntimeException.class, () ->
            projectService.addMember(memberEmail, project.getId(), memberUserId)
        );
    }
    @Test
    @Transactional
    void testDeleteProject() {
        // 1. Create test project
        ProjectCreateBody createBody = new ProjectCreateBody();
        createBody.setName("Project To Delete");
        ProjectDTO project = projectService.createProject(ownerEmail, createBody);

        // 2. Verify project creation succeeded
        assertNotNull(project);

        // 3. Delete project
        assertDoesNotThrow(() ->
                projectService.deleteProject(ownerEmail, project.getId())
        );

        // 4. Verify project has been deleted
        assertThrows(RuntimeException.class, () ->
                projectService.getProject(ownerEmail, project.getId())
        );
    }

    @Test
    void testDeleteProjectRollback() {
        // 1. Create test project
        ProjectCreateBody createBody = new ProjectCreateBody();
        createBody.setName("Project For Rollback Test");
        createBody.setDescription("Test Description");
        ProjectDTO project = projectService.createProject(ownerEmail, createBody);
        
        // 2. Verify project creation succeeded
        assertNotNull(project);
        assertEquals("Project For Rollback Test", project.getName());
        assertEquals(ownerUserId, project.getOwnerId());
        
        // 3. Add a member to test member relationship rollback
        projectService.addMember(ownerEmail, project.getId(), memberUserId);
        
        // 4. Attempt to delete project and trigger rollback
        Exception exception = assertThrows(RuntimeException.class, () ->
            projectService.deleteProjectRollback(ownerEmail, project.getId())
        );
        assertTrue(exception.getMessage().contains("Simulated error"));
        
        // 5. Verify project still exists (rollback succeeded)
        ProjectDTO existingProject = projectService.getProject(ownerEmail, project.getId());
        assertNotNull(existingProject);
        assertEquals(project.getId(), existingProject.getId());
        
        // 6. Verify project member relationship still exists (rollback succeeded)
        List<MemberDTO> members = projectService.getProjectMembers(ownerEmail, project.getId());
        assertFalse(members.isEmpty());
        assertTrue(members.stream().anyMatch(m -> m.getUserId().equals(memberUserId)));
    }
} 
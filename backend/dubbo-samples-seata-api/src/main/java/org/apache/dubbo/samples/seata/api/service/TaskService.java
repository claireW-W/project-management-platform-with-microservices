package org.apache.dubbo.samples.seata.api.service;

import org.apache.dubbo.samples.seata.api.dto.*;

import java.util.List;

public interface TaskService {
    // Sprint related methods
    SprintDTO getSprintById(String email, Integer sprintId);
    List<SprintDTO> getProjectSprints(String email, Integer projectId);
    SprintDTO createSprint(String email, Integer projectId, SprintCreateBody createBody);
    SprintDTO updateSprint(String email, Integer sprintId, SprintUpdateBody updateBody);
    void deleteSprint(String email, Integer sprintId);

    // Task related methods
    TaskDTO getTaskById(String email, Integer taskId);
    List<TaskDTO> getProjectTasks(String email, Integer projectId);
    List<TaskDTO> getSprintTasks(String email, Integer projectId, Integer sprintId);
    TaskDTO createTask(String email, Integer projectId, TaskCreateBody createBody);
    TaskDTO updateTask(String email, Integer taskId, TaskUpdateBody updateBody);
    void deleteTask(String email, Integer taskId);

    // Method to delete all sprints and tasks related to a project
    void deleteProjectRelatedItems(Integer projectId);

    // Method to sync new user
    void syncNewUser(Integer userId, String name, String email, String password);

    // Method to remove user related data
    void removeUserData(String email);
} 
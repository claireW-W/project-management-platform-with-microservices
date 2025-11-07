package org.apache.dubbo.samples.seata.user.service;

import org.apache.dubbo.config.annotation.DubboReference;
import org.apache.dubbo.config.annotation.DubboService;
import org.apache.dubbo.samples.seata.api.service.ProjectService;
import org.apache.dubbo.samples.seata.api.dto.UserUpdateBody;
import org.apache.dubbo.samples.seata.api.entity.User;
import org.apache.dubbo.samples.seata.user.repository.UserRepository;
import org.springframework.beans.BeanUtils;
import org.apache.dubbo.samples.seata.api.service.UserService;
import org.apache.dubbo.samples.seata.api.dto.UserDTO;
import org.apache.dubbo.samples.seata.api.util.BeanCopyUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.apache.seata.spring.annotation.GlobalTransactional;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.apache.dubbo.samples.seata.user.exception.UserOperationException;
import org.apache.dubbo.samples.seata.api.service.TaskService;

import java.util.List;
import java.util.stream.Collectors;

@DubboService
@Service
@Transactional
public class UserServiceImpl implements UserService {

    private final UserRepository userRepository;

    @DubboReference(check = false)
    private ProjectService projectService;

    @DubboReference(check = false)
    private TaskService taskService;

    private final BCryptPasswordEncoder passwordEncoder;

    private final JwtService jwtService;

    public UserServiceImpl(UserRepository userRepository, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = new BCryptPasswordEncoder();
        this.jwtService = jwtService;
    }

    @Override
    public List<UserDTO> getAllUsers() {
        return userRepository.findAll().stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
    }

    @Override
    public UserDTO updateUser(Integer userId, UserUpdateBody userUpdateBody) {
        return userRepository.findById(userId)
                .map(user -> {
                    boolean needNewToken = false;
                    // Check if password was modified
                    if (userUpdateBody.getPassword() != null && !userUpdateBody.getPassword().isEmpty()) {
                        userUpdateBody.setPassword(passwordEncoder.encode(userUpdateBody.getPassword()));
                        needNewToken = true;
                    }

                    // Update user information
                    BeanCopyUtils.copyNonNullProperties(userUpdateBody, user);
                    User savedUser = userRepository.save(user);
                    UserDTO userDTO = convertToDTO(savedUser);

                    // Generate new token if needed
                    if (needNewToken) {
                        String newToken = jwtService.generateToken(savedUser);
                        userDTO.setNewToken(newToken);
                        userDTO.setExpiresIn(jwtService.getExpirationTime());
                    }

                    return userDTO;
                })
                .orElseThrow(() -> new UserOperationException("User not found", "USER_NOT_FOUND"));
    }

    @Override
    @GlobalTransactional
    public void deleteUser(Integer userId, boolean force) {
        // Check if user exists
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new UserOperationException("User not found", "USER_NOT_FOUND"));

        // If not force delete, check if user is project owner
        if (!force && projectService.isUserProjectOwner(user.getEmail())) {
            throw new UserOperationException(
                "Cannot delete user who owns projects. Use force delete if needed.",
                "USER_OWNS_PROJECTS"
            );
        }

        try {
            // First handle project related data
            projectService.handleUserDeletion(user.getEmail());
            // Delete user data in project service
            projectService.removeUserData(user.getEmail());
            // Delete user data in task service
            taskService.removeUserData(user.getEmail());
            // Finally delete user data
            userRepository.delete(user);
        } catch (Exception e) {
            throw new UserOperationException(
                "Failed to delete user: " + e.getMessage(),
                "DELETE_USER_FAILED"
            );
        }
    }

    @Override
    @GlobalTransactional
    public void deleteUserRollback(Integer userId) {
        // Check if user exists
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new RuntimeException("User not found"));

        // Handle project related data
        projectService.handleUserDeletion(user.getEmail());

        // Delete user data
        userRepository.delete(user);
        
        // Throw exception to trigger rollback
        throw new RuntimeException("Simulated error for testing rollback");
    }

    @Override
    @GlobalTransactional
    public UserDTO getUserById(Integer userId) {
        return userRepository.findById(userId)
                .map(this::convertToDTO)
                .orElseThrow(() -> new UserOperationException("User not found", "USER_NOT_FOUND"));
    }

    private UserDTO convertToDTO(User user) {
        UserDTO dto = new UserDTO();
        BeanUtils.copyProperties(user, dto);
        return dto;
    }
}

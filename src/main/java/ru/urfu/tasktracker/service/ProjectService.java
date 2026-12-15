package ru.urfu.tasktracker.service;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.urfu.tasktracker.entity.Project;
import ru.urfu.tasktracker.repository.ProjectRepository;
import ru.urfu.tasktracker.repository.TaskRepository;

import java.io.Serializable;

@Service
public class ProjectService {
    public record ProjectCard(Long id, String name, int taskCount) implements Serializable {}
    public record TaskAdded(Long projectId) {}

    private final ProjectRepository projects;
    private final TaskRepository tasks;
    private final ApplicationEventPublisher events;

    public ProjectService(ProjectRepository projects, TaskRepository tasks, ApplicationEventPublisher events) {
        this.projects = projects;
        this.tasks = tasks;
        this.events = events;
    }

    @Cacheable(value = "projects", key = "#id")
    @Transactional(readOnly = true)
    public ProjectCard getCard(Long id) {
        Project project = findProject(id);
        return new ProjectCard(id, project.getName(), project.getTasks().size());
    }

    @CacheEvict(value = "projects", key = "#id")
    @Transactional
    public Long addTask(Long id, String title) {
        if (title.isBlank() || title.length() > 255) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Название должно содержать от 1 до 255 символов");
        }
        Project project = findProject(id);
        Long taskId = tasks.save(project.addTask(title.trim(), "TODO")).getId();
        events.publishEvent(new TaskAdded(id));
        return taskId;
    }

    private Project findProject(Long id) {
        return projects.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}

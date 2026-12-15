package ru.urfu.tasktracker;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import ru.urfu.tasktracker.service.ProjectRanking;
import ru.urfu.tasktracker.service.ProjectService;

import java.time.Duration;
import java.util.List;

@RestController
@RequestMapping("/projects")
public class ProjectController {
    private final ProjectService projects;
    private final ProjectRanking ranking;
    private final StringRedisTemplate redis;

    public ProjectController(ProjectService projects, ProjectRanking ranking, StringRedisTemplate redis) {
        this.projects = projects;
        this.ranking = ranking;
        this.redis = redis;
    }

    @GetMapping("/{id}")
    public ProjectService.ProjectCard getProject(@PathVariable Long id) {
        var card = projects.getCard(id);
        String key = "views:project:" + id;
        Long views = redis.opsForValue().increment(key);
        if (views == 1) {
            redis.expire(key, Duration.ofHours(1));
        }
        return card;
    }

    @PostMapping("/{id}/tasks")
    @ResponseStatus(HttpStatus.CREATED)
    public Long addTask(@PathVariable Long id, @RequestParam String title) {
        return projects.addTask(id, title);
    }

    @GetMapping("/top")
    public List<ProjectRanking.Position> top(@RequestParam(defaultValue = "5") int limit) {
        return ranking.top(limit);
    }

    @GetMapping("/{id}/rank")
    public ProjectRanking.Position rank(@PathVariable Long id) {
        return ranking.rank(id);
    }
}

package ru.urfu.tasktracker.service;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;
import ru.urfu.tasktracker.entity.Project;
import ru.urfu.tasktracker.repository.ProjectRepository;

import java.util.ArrayList;
import java.util.List;

@Service
public class ProjectRanking {
    private static final String KEY = "ranking:projects";
    private final StringRedisTemplate redis;
    private final ProjectRepository projects;

    public record Position(Long id, String name, long taskCount, long rank) {}

    public ProjectRanking(StringRedisTemplate redis, ProjectRepository projects) {
        this.redis = redis;
        this.projects = projects;
    }

    @Transactional(readOnly = true)
    public void rebuild() {
        redis.delete(KEY);
        for (Project project : projects.findAll()) {
            redis.opsForZSet().add(KEY, project.getId().toString(), project.getTasks().size());
        }
    }

    @TransactionalEventListener
    public void onTaskAdded(ProjectService.TaskAdded event) {
        redis.opsForZSet().incrementScore(KEY, event.projectId().toString(), 1);
    }

    @Transactional(readOnly = true)
    public List<Position> top(int limit) {
        if (limit < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        var entries = redis.opsForZSet().reverseRangeWithScores(KEY, 0, limit - 1L);
        List<Position> result = new ArrayList<>();
        for (var entry : entries) {
            Long id = Long.valueOf(entry.getValue());
            result.add(position(id, entry.getScore().longValue(), result.size() + 1L));
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Position rank(Long id) {
        Long index = redis.opsForZSet().reverseRank(KEY, id.toString());
        Double score = redis.opsForZSet().score(KEY, id.toString());
        if (index == null || score == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return position(id, score.longValue(), index + 1);
    }

    private Position position(Long id, long count, long rank) {
        Project project = projects.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return new Position(id, project.getName(), count, rank);
    }
}

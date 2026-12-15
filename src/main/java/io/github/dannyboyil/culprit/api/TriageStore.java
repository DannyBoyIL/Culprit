package io.github.dannyboyil.culprit.api;

import io.github.dannyboyil.culprit.api.TriageView.FailureView;
import io.github.dannyboyil.culprit.api.TriageView.GroupView;
import io.github.dannyboyil.culprit.report.UnifiedDiff;
import io.github.dannyboyil.culprit.triage.Category;
import io.github.dannyboyil.culprit.triage.Usage;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

/** Triages in Postgres. */
@Repository
@ConditionalOnWebApplication
public class TriageStore {

  private final JdbcClient db;

  TriageStore(JdbcClient db) {
    this.db = db;
  }

  public Optional<UUID> idFor(String inputHash) {
    return db.sql("select id from triage where input_hash = ?")
        .param(inputHash)
        .query(UUID.class)
        .optional();
  }

  /** Saves a triage. When the same input was saved meanwhile, that one stays and its id returns. */
  @Transactional
  public UUID save(String inputHash, TriageView view, String diff, Usage usage) {
    UUID id = UUID.randomUUID();
    int inserted =
        db.sql(
                """
                insert into triage (id, input_hash, triaged_by, commit_message, diff,
                                    model_calls, input_tokens, output_tokens, fallbacks)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?)
                on conflict (input_hash) do nothing
                """)
            .params(
                id,
                inputHash,
                view.triagedBy(),
                view.commitMessage(),
                diff,
                usage.modelCalls(),
                usage.inputTokens(),
                usage.outputTokens(),
                usage.fallbacks())
            .update();
    if (inserted == 0) {
      return idFor(inputHash).orElseThrow();
    }
    for (int g = 0; g < view.groups().size(); g++) {
      GroupView group = view.groups().get(g);
      long groupId =
          db.sql(
                  """
                  insert into failure_group (triage_id, position, category, suspect_file, explanation)
                  values (?, ?, ?, ?, ?) returning id
                  """)
              .params(id, g, group.category().name(), group.suspectFile(), group.explanation())
              .query(Long.class)
              .single();
      for (int f = 0; f < group.failures().size(); f++) {
        FailureView failure = group.failures().get(f);
        db.sql(
                """
                insert into failure (group_id, position, test, flaky, type, message, trace)
                values (?, ?, ?, ?, ?, ?, ?)
                """)
            .params(
                groupId,
                f,
                failure.test(),
                failure.flaky(),
                failure.type(),
                failure.message(),
                failure.trace())
            .update();
      }
    }
    return id;
  }

  @Transactional(readOnly = true)
  public Optional<TriageView> find(UUID id) {
    return db.sql("select * from triage where id = ?")
        .param(id)
        .query((rs, n) -> {
          List<GroupView> groups = groups(id, UnifiedDiff.parse(rs.getString("diff")));
          return new TriageView(
              id.toString(),
              rs.getObject("created_at", OffsetDateTime.class).toInstant(),
              rs.getString("triaged_by"),
              rs.getInt("fallbacks") > 0,
              rs.getString("commit_message"),
              groups.stream().mapToInt(g -> g.failures().size()).sum(),
              groups);
        })
        .optional();
  }

  private List<GroupView> groups(UUID triageId, UnifiedDiff diff) {
    List<GroupView> groups = new ArrayList<>();
    db.sql(
            """
            select g.position as group_position, g.category, g.suspect_file, g.explanation,
                   f.test, f.flaky, f.type, f.message, f.trace
            from failure_group g join failure f on f.group_id = g.id
            where g.triage_id = ?
            order by g.position, f.position
            """)
        .param(triageId)
        .query(rs -> {
          if (rs.getInt("group_position") == groups.size()) {
            String file = rs.getString("suspect_file");
            groups.add(
                new GroupView(
                    Category.valueOf(rs.getString("category")),
                    file,
                    TriageView.suspectDiff(diff, file),
                    rs.getString("explanation"),
                    new ArrayList<>()));
          }
          groups
              .getLast()
              .failures()
              .add(
                  new FailureView(
                      rs.getString("test"),
                      rs.getBoolean("flaky"),
                      rs.getString("type"),
                      rs.getString("message"),
                      rs.getString("trace")));
        });
    return groups;
  }
}

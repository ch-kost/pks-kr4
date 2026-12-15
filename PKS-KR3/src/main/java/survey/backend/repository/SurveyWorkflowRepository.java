package survey.backend.repository;

import jakarta.persistence.*;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class SurveyWorkflowRepository {
  @PersistenceContext EntityManager em;

  public long legacy(UUID id) {
    return ((Number)
            em.createNativeQuery("select id from surveys where uuid=:id")
                .setParameter("id", id)
                .getSingleResult())
        .longValue();
  }

  public void lock(UUID id) {
    if (em.createNativeQuery("select id from surveys where uuid=:id for update")
        .setParameter("id", id)
        .getResultList()
        .isEmpty()) throw new survey.backend.error.NotFoundException("Опрос не найден");
  }

  public List<Object[]> questions(long id) {
    return em.createNativeQuery(
            "select q.id,q.position,q.text,o.id,o.text from questions q join options o on"
                + " o.question_id=q.id where q.survey_id=:id order by q.position,o.id")
        .setParameter("id", id)
        .getResultList();
  }

  public void clear(long id) {
    em.createNativeQuery("delete from options where survey_id=:id")
        .setParameter("id", id)
        .executeUpdate();
    em.createNativeQuery("delete from questions where survey_id=:id")
        .setParameter("id", id)
        .executeUpdate();
  }

  public void question(long id, int position, String text, List<String> options) {
    long q =
        ((Number)
                em.createNativeQuery(
                        "insert into questions(survey_id,position,text) values(:s,:p,:t) returning"
                            + " id")
                    .setParameter("s", id)
                    .setParameter("p", position)
                    .setParameter("t", text)
                    .getSingleResult())
            .longValue();
    for (String choice : options)
      em.createNativeQuery("insert into options(survey_id,question_id,text) values(:s,:q,:t)")
          .setParameter("s", id)
          .setParameter("q", q)
          .setParameter("t", choice)
          .executeUpdate();
  }

  public boolean voted(long id, long user) {
    return ((Number)
                em.createNativeQuery("select count(*) from votes where survey_id=:s and user_id=:u")
                    .setParameter("s", id)
                    .setParameter("u", user)
                    .getSingleResult())
            .longValue()
        > 0;
  }

  public void answer(long id, long user, long question, long option) {
    em.createNativeQuery(
            "insert into votes(survey_id,user_id,question_id,option_id) values(:s,:u,:q,:o)")
        .setParameter("s", id)
        .setParameter("u", user)
        .setParameter("q", question)
        .setParameter("o", option)
        .executeUpdate();
  }

  public List<Object[]> results(long id) {
    return em.createNativeQuery(
            "select q.id,q.position,q.text,o.id,o.text,count(v.id) from questions q join options o"
                + " on o.question_id=q.id left join votes v on v.option_id=o.id where"
                + " q.survey_id=:s group by q.id,q.position,q.text,o.id,o.text order by"
                + " q.position,o.id")
        .setParameter("s", id)
        .getResultList();
  }
}

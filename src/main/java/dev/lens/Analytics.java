package dev.lens;

import java.util.*;
import jakarta.servlet.http.HttpSession;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class Reports {
    private final JdbcTemplate db;
    Reports(JdbcTemplate db) { this.db=db; }

    @Transactional(readOnly=true,timeout=12)
    public List<Map<String,Object>> execute(Language.Query query) {
        var statement=Language.compile(query);
        return db.queryForList(statement.sql(),statement.args().toArray());
    }
}

@RestController
@RequestMapping("/api")
class Analytics {
    private final Interpreter interpreter;
    private final Reports reports;
    private final JdbcTemplate db;
    Analytics(Interpreter interpreter,Reports reports,JdbcTemplate db) {
        this.interpreter=interpreter; this.reports=reports; this.db=db;
    }
    record Request(String input,String mode) {}
    record History(String input,String query) {}

    @SuppressWarnings("unchecked")
    private List<History> history(HttpSession session) {
        synchronized(session) {
            if(session.getAttribute("recent")==null) session.setAttribute("recent",new ArrayList<History>());
            return (List<History>)session.getAttribute("recent");
        }
    }

    @GetMapping("/session")
    public Map<String,Object> session(CsrfToken csrf,HttpSession session) {
        var recent=history(session);
        var imports=db.queryForList("select source,rows_loaded from imports order by source");
        synchronized(recent) {
            return Map.of("token",csrf.getToken(),"examples",Interpreter.examples,"history",List.copyOf(recent),
                "model",interpreter.enabled(),"months",imports);
        }
    }

    @PostMapping("/query")
    public ResponseEntity<?> ask(@RequestBody Request request,HttpSession session) {
        try {
            var translation=interpreter.translate(request.input,request.mode);
            var query=Language.parse(translation.query());
            long start=System.nanoTime();
            var rows=reports.execute(query);
            long elapsed=(System.nanoTime()-start)/1000000;
            var recent=history(session);
            synchronized(recent) {
                recent.addFirst(new History(request.input,translation.query()));
                if(recent.size()>10) recent.removeLast();
            }
            return ResponseEntity.ok(Map.of("query",translation.query(),"source",translation.source(),
                "metric",query.measure(),"group",query.group(),"unit",query.measure().unit,
                "definition",query.measure().definition,"rows",rows,"databaseMs",elapsed));
        } catch(IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("message","Unsupported question or invalid query. Check the syntax and Q1 2024 coverage."));
        } catch(java.io.IOException | InterruptedException e) {
            if(e instanceof InterruptedException) Thread.currentThread().interrupt();
            return ResponseEntity.status(503).body(Map.of("message","Local model unavailable. Try a guided example or structured query."));
        }
    }
}

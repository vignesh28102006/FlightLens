package dev.lens;

import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class Interpreter {
    static final Map<String,String> examples=new LinkedHashMap<>();
    static {
        examples.put("Which airlines had the highest cancellation rates?","CANCELLATION BY AIRLINE MIN 1000");
        examples.put("Which airports had the longest departure delays?","DEPARTURE BY ORIGIN MIN 1000");
        examples.put("Compare arrival delays across months","ARRIVAL BY MONTH");
        examples.put("What share of delay minutes came from weather each month?","WEATHER BY MONTH");
        examples.put("Which airlines flew the most flights from JFK?","FLIGHTS BY AIRLINE WHERE ORIGIN=JFK");
        examples.put("Which destinations had the lowest late arrival rates?","LATE BY DESTINATION MIN 1000 ASC");
    }
    private final ObjectMapper mapper;
    private final String url,model;
    private final HttpClient client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    Interpreter(ObjectMapper mapper,@Value("${OLLAMA_URL:}") String url,@Value("${OLLAMA_MODEL:qwen2.5:3b}") String model) {
        this.mapper=mapper; this.url=url; this.model=model;
    }
    boolean enabled() { return !url.isBlank(); }

    record Translation(String query,String source) {}
    Translation translate(String input,String mode) throws java.io.IOException, InterruptedException {
        if(input==null || input.isBlank() || input.length()>350) throw new IllegalArgumentException();
        String text=input.strip();
        if("query".equals(mode)) return new Translation(text,"Query language");
        if("guided".equals(mode)) {
            for(var entry:examples.entrySet()) {
                if(entry.getKey().replace("?","").equalsIgnoreCase(text.replace("?","")))
                    return new Translation(entry.getValue(),"Guided example");
            }
            throw new IllegalArgumentException();
        }
        if(!"model".equals(mode) || !enabled()) throw new IllegalArgumentException();
        var system="""
            Translate one question about US domestic flights in January to March 2024.
            Return only a JSON object with a single string property query.
            Use this grammar, omitting optional clauses unless requested:
            METRIC BY GROUP [WHERE FIELD=VALUE [AND FIELD=VALUE]] [MIN integer] [ASC|DESC] [LIMIT integer]
            METRIC: FLIGHTS (count), CANCELLATION (percent), ARRIVAL (mean delay minutes),
            DEPARTURE (mean delay minutes), LATE (percent arriving 15+ minutes late), WEATHER (share of delay minutes).
            GROUP and FIELD: AIRLINE, ORIGIN, DESTINATION, MONTH.
            Values are unquoted uppercase IATA codes or 2024-01, 2024-02, 2024-03.
            Use only one grouping. Defaults: highest first, limit 10, minimum 1. Lowest uses ASC.
            MIN is a minimum flight count, LIMIT is the number of groups.
            Return an empty query for unsupported requests, dates or metrics. Never return SQL.
            Example: Top 5 carriers from ORD by flight count in March -> FLIGHTS BY AIRLINE WHERE ORIGIN=ORD AND MONTH=2024-03 LIMIT 5
            """;
        String body=mapper.writeValueAsString(Map.of("model",model,"system",system,"prompt",text,
            "format","json","stream",false,"options",Map.of("temperature",0,"num_predict",120)));
        var request=HttpRequest.newBuilder(URI.create(url+"/api/generate")).timeout(Duration.ofSeconds(90))
            .header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
        var response=client.send(request,HttpResponse.BodyHandlers.ofString());
        if(response.statusCode()!=200) throw new java.io.IOException("Model unavailable");
        String json=mapper.readTree(response.body()).path("response").asText();
        return new Translation(mapper.readTree(json).path("query").asText(),model);
    }
}


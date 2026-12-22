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
        var schema=Map.of("type","object","required",List.of("metric","group"),
            "properties",Map.of(
                "metric",Map.of("type","string","enum",List.of("FLIGHTS","CANCELLATION","ARRIVAL","DEPARTURE","LATE","WEATHER","UNSUPPORTED")),
                "group",Map.of("type","string","enum",List.of("AIRLINE","ORIGIN","DESTINATION","MONTH","UNSUPPORTED"))),
            "additionalProperties",false);
        String system="""
            Classify the flight analytics question into a metric and one grouping.
            For metric use FLIGHTS for counts, CANCELLATION for cancellation rate,
            ARRIVAL for mean arrival delay, DEPARTURE for mean departure delay,
            LATE for late arrival percentage, WEATHER for share of weather delay minutes.
            For group use MONTH for monthly or by month, AIRLINE for carriers or airlines,
            ORIGIN for departure airports, DESTINATION for arrival airports.
            A named airport, month or airline is a filter and is handled separately.
            For unsupported questions or missing grouping use UNSUPPORTED.
            """;
        String body=mapper.writeValueAsString(Map.of("model",model,"system",system,"prompt",Constraints.forModel(text),
            "format",schema,"stream",false,"options",Map.of("temperature",0,"num_predict",80)));
        var request=HttpRequest.newBuilder(URI.create(url+"/api/generate")).timeout(Duration.ofSeconds(90))
            .header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build();
        var response=client.send(request,HttpResponse.BodyHandlers.ofString());
        if(response.statusCode()!=200) throw new java.io.IOException("Model unavailable");
        String json=mapper.readTree(response.body()).path("response").asText();
        var intent=mapper.readTree(json);
        String query=compose(text,intent.path("metric").asText(),intent.path("group").asText());
        return new Translation(query,model+" + explicit filters");
    }

    static String compose(String text,String metric,String group) {
        Language.Measure.valueOf(metric);
        Language.Dimension.valueOf(group);
        return Constraints.apply(text,metric+" BY "+group);
    }
}

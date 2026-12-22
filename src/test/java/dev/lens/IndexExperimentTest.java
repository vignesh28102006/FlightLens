package dev.lens;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import java.nio.file.Path;
import java.sql.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="BENCHMARK",matches="yes")
class IndexExperimentTest {
    @Test void comparePlans() throws Exception {
        var env=System.getenv();
        var mapper=new ObjectMapper();
        String source="FLIGHTS BY AIRLINE WHERE ORIGIN=ORD AND MONTH=2024-02 LIMIT 5";
        var plan=Language.compile(Language.parse(source));
        try(Connection conn=DriverManager.getConnection(env.get("DB_URL"),env.getOrDefault("DB_USER","flights"),env.get("DB_PASSWORD"));
            Statement settings=conn.createStatement()) {
            conn.setAutoCommit(false);
            conn.setReadOnly(true);
            settings.execute("set local statement_timeout='20s'");
            settings.execute("set local max_parallel_workers_per_gather=0");
            settings.execute("set local jit=off");
            Map<String,List<Double>> times=Map.of("planner",new ArrayList<>(),"sequential",new ArrayList<>());
            Map<String,Object> samples=new LinkedHashMap<>();
            List<String> reference=null;
            for(int i=0;i<22;i++) {
                boolean normal=i%2==0;
                String label=normal?"planner":"sequential";
                for(String type:List.of("indexscan","indexonlyscan","bitmapscan"))
                    settings.execute("set local enable_"+type+"="+(normal?"on":"off"));
                if(i<2) {
                    var values=new ArrayList<String>();
                    try(var query=prepare(conn,"",plan);var result=query.executeQuery()) {
                        while(result.next()) values.add(result.getString(1)+":"+result.getLong(2));
                    }
                    assertEquals(5,values.size());
                    if(reference==null) reference=values;
                    else assertEquals(reference,values);
                }
                try(var query=prepare(conn,"explain (analyze, buffers, format json) ",plan);
                    var result=query.executeQuery()) {
                    assertTrue(result.next());
                    var record=mapper.readTree(result.getString(1)).get(0);
                    if(i>=2) times.get(label).add(record.get("Execution Time").asDouble());
                    samples.put(label,record.get("Plan"));
                }
            }
            mapper.writerWithDefaultPrettyPrinter().writeValue(Path.of("index-results.json").toFile(),
                Map.of("query",source,"timingsMs",times,"plans",samples,"answer",reference));
            conn.rollback();
        }
    }
    private PreparedStatement prepare(Connection c,String prefix,Language.Statement plan) throws SQLException {
        var stmt=c.prepareStatement(prefix+plan.sql());
        for(int i=0;i<plan.args().size();i++) stmt.setObject(i+1,plan.args().get(i));
        return stmt;
    }
}

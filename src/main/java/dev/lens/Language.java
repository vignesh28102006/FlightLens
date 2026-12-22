package dev.lens;

import java.util.*;
import java.util.regex.Pattern;

final class Language {
    enum Measure {
        FLIGHTS("count(*)","flights","Scheduled records, including cancellations."),
        CANCELLATION("100.0*count(*) filter(where cancelled)/count(*)","%","Cancelled flights divided by all scheduled records."),
        DEPARTURE("avg(departure)","min","Mean signed departure delay. Early departures reduce the average. Missing delays are excluded."),
        ARRIVAL("avg(arrival)","min","Mean signed arrival delay among records with arrival delay."),
        LATE("100.0*count(*) filter(where arrival>=15)/nullif(count(arrival),0)","%","Arrivals at least 15 minutes late divided by flights with arrival delay."),
        WEATHER("100.0*sum(weather::bigint)/nullif(sum(weather::bigint+carrier::bigint+nas::bigint+security::bigint+late_aircraft::bigint),0)",
            "%","Weather minutes as a share of the five reported delay causes. Excludes incomplete cause records.");
        final String sql,unit,definition;
        Measure(String sql,String unit,String definition) {
            this.sql=sql; this.unit=unit; this.definition=definition;
        }
    }

    enum Dimension {
        AIRLINE("airline","[A-Z0-9]{2}"),ORIGIN("origin","[A-Z]{3}"),
        DESTINATION("destination","[A-Z]{3}"),MONTH("to_char(flight_date,'YYYY-MM')","2024-0[123]");
        final String sql,pattern;
        Dimension(String sql,String pattern) { this.sql=sql; this.pattern=pattern; }
    }
    record Filter(Dimension field,String value) {}
    record Query(Measure measure,Dimension group,List<Filter> filters,int minimum,boolean ascending,int limit) {}
    record Statement(String sql,List<Object> args) {}

    private static final Pattern TOKEN=Pattern.compile("[A-Z0-9-]+|=|\\s+");
    private final Queue<String> tokens=new ArrayDeque<>();
    private Language(String text) {
        if(text==null || text.length()>350) throw invalid();
        var lexer=TOKEN.matcher(text.toUpperCase(Locale.ROOT));
        int end=0;
        while(lexer.find()) {
            if(lexer.start()!=end) throw invalid();
            if(!lexer.group().isBlank()) tokens.add(lexer.group());
            end=lexer.end();
        }
        if(end!=text.length()) throw invalid();
    }
    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("Check the metric, dimension, filters and limits.");
    }
    private boolean take(String word) {
        if(!word.equals(tokens.peek())) return false;
        tokens.remove(); return true;
    }
    private String word() {
        if(tokens.isEmpty()) throw invalid();
        return tokens.remove();
    }
    private int bounded(int max) {
        int value=Integer.parseInt(word());
        if(value<1 || value>max) throw invalid();
        return value;
    }
    static Query parse(String text) { return new Language(text).query(); }

    private Query query() {
        Measure measure=Measure.valueOf(word());
        if(!take("BY")) throw invalid();
        Dimension group=Dimension.valueOf(word());
        var filters=new ArrayList<Filter>();
        var used=EnumSet.noneOf(Dimension.class);
        if(take("WHERE")) do {
            Dimension field=Dimension.valueOf(word());
            if(!used.add(field) || !take("=")) throw invalid();
            String value=word();
            if(!value.matches(field.pattern)) throw invalid();
            filters.add(new Filter(field,value));
        } while(take("AND"));
        int minimum=take("MIN")?bounded(2000000):1;
        boolean asc=take("ASC");
        if(!asc) take("DESC");
        int limit=take("LIMIT")?bounded(50):10;
        if(!tokens.isEmpty()) throw invalid();
        return new Query(measure,group,List.copyOf(filters),minimum,asc,limit);
    }

    static Statement compile(Query q) {
        List<Object> params=new ArrayList<>();
        StringBuilder sql=new StringBuilder("select "+q.group.sql+" as label, count(*) as flights, round(("+
            q.measure.sql+")::numeric,2) as value from flights where true");
        if(q.measure==Measure.WEATHER)
            sql.append(" and num_nonnulls(weather,carrier,nas,security,late_aircraft)=5");
        for(Filter f:q.filters) {
            if(f.field==Dimension.MONTH) {
                var start=java.time.LocalDate.parse(f.value+"-01");
                sql.append(" and flight_date>=? and flight_date<?");
                params.add(start); params.add(start.plusMonths(1));
            } else {
                sql.append(" and ").append(f.field.sql).append("=?");
                params.add(f.value);
            }
        }
        sql.append(" group by 1 having count(*)>=? order by value ")
           .append(q.ascending?"asc":"desc").append(" nulls last,label limit ?");
        params.add(q.minimum); params.add(q.limit);
        return new Statement(sql.toString(),List.copyOf(params));
    }
}

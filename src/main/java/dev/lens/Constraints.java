package dev.lens;

import java.util.*;
import java.util.regex.Pattern;

/** Only user-supplied values are allowed to become filters. */
final class Constraints {
    private static final List<String> MONTHS=List.of("JANUARY","FEBRUARY","MARCH");
    private static final List<String> NUMBERS=List.of("ZERO","ONE","TWO","THREE","FOUR","FIVE","SIX","SEVEN","EIGHT","NINE","TEN");

    // Preserve grouping phrases while hiding calendar literals from the classifier.
    static String forModel(String text) {
        return text.replaceAll("(?i)\\b(?:in|during|for)\\s+(?:january|february|march|jan|feb|mar)(?:\\s+2024)?\\b","")
                   .replaceAll("\\b2024-0[123]\\b","");
    }

    static String apply(String text,String head) {
        String upper=text.toUpperCase(Locale.ROOT);
        if (Pattern.compile("\\b(20(?!24)\\d\\d|APRIL|MAY|JUNE|JULY|AUGUST|SEPTEMBER|OCTOBER|NOVEMBER|DECEMBER|2024-(?!0[123]\\b)\\d+)\\b")
                .matcher(upper).find()) throw new IllegalArgumentException();
        List<String> filters=new ArrayList<>();
        for(int i=0;i<3;i++) {
            String month=MONTHS.get(i);
            String value="2024-0"+(i+1);
            if(Pattern.compile("\\b("+month+"|"+month.substring(0,3)+"|"+value+")\\b").matcher(upper).find())
                filters.add("MONTH="+value);
        }
        var airport=Pattern.compile("(?i:\\b(from|departing|leaving|to|arriving at)\\s+)([A-Z]{3})\\b").matcher(text);
        while(airport.find()) {
            String direction=airport.group(1).toUpperCase(Locale.ROOT);
            filters.add((direction.equals("TO")||direction.equals("ARRIVING AT")?"DESTINATION=":"ORIGIN=")+airport.group(2));
        }
        var airline=Pattern.compile("(?i:\\b(?:for|on|carrier|airline|operated by)\\s+)([A-Z0-9]{2})\\b").matcher(text);
        while(airline.find()) filters.add("AIRLINE="+airline.group(1));
        StringBuilder query=new StringBuilder(head);
        if(!filters.isEmpty()) query.append(" WHERE ").append(String.join(" AND ",filters));
        var minimum=Pattern.compile("\\b(?:MINIMUM(?: OF)?|AT LEAST) ([0-9,]+)").matcher(upper);
        if(minimum.find()) query.append(" MIN ").append(minimum.group(1).replace(",",""));
        if(Pattern.compile("\\b(LOWEST|FEWEST|SHORTEST|BOTTOM|ASCENDING)\\b").matcher(upper).find())
            query.append(" ASC");
        var limit=Pattern.compile("\\b(?:TOP|BOTTOM|LIMIT) (\\d+|[A-Z]+)\\b").matcher(upper);
        if(limit.find()) {
            String n=limit.group(1);
            if(NUMBERS.contains(n)) query.append(" LIMIT ").append(NUMBERS.indexOf(n));
            else if(n.matches("\\d+")) query.append(" LIMIT ").append(n);
        }
        return query.toString();
    }
}

package com.example.order_service;
import java.net.URI;
import java.net.http.*;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
class OrderApiTests {
    @LocalServerPort int port;
    final HttpClient client=HttpClient.newHttpClient();
    final JsonMapper json=new JsonMapper();
    HttpResponse<String> call(String method,String path,String body) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create("http://localhost:"+port+"/api/orders"+path))
            .header("Content-Type","application/json").method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    @Test void orderAggregateCrudAndExactTotals() throws Exception {
        String input="""
            {"customerName":"Khách test","phone":"0901234567","address":"123 Nguyễn Trãi",
             "status":"PENDING","items":[{"productId":1,"productName":"Điện thoại A","unitPrice":100.10,"quantity":3},
             {"productId":2,"productName":"Điện thoại B","unitPrice":20.25,"quantity":2}]}
            """;
        var created=call("POST","",input);assertEquals(201,created.statusCode(),created.body());
        var body=json.readTree(created.body());long id=body.get("id").asLong();
        assertEquals(0,new BigDecimal("340.80").compareTo(body.get("totalAmount").decimalValue()));
        assertEquals(2,body.get("items").size());
        assertEquals(200,call("GET","",null).statusCode());
        assertEquals(200,call("GET","/"+id,null).statusCode());
        var updated=call("PUT","/"+id,input.replace("PENDING","CONFIRMED").replace("\"quantity\":3","\"quantity\":1"));
        assertEquals(200,updated.statusCode(),updated.body());
        assertEquals(0,new BigDecimal("140.60").compareTo(json.readTree(updated.body()).get("totalAmount").decimalValue()));
        assertEquals(2,json.readTree(call("GET","/"+id,null).body()).get("items").size());
        assertEquals(400,call("POST","",input.replace("\"quantity\":3","\"quantity\":0")).statusCode());
        assertEquals(400,call("POST","",input.replace("PENDING","BAD_STATUS")).statusCode());
        assertEquals(400,call("POST","",input.replace("0901234567","abc")).statusCode());
        assertEquals(400,call("POST","",input.replace("100.10","9999999999999.99")).statusCode());
        assertEquals(204,call("DELETE","/"+id,null).statusCode());
        assertEquals(404,call("GET","/"+id,null).statusCode());
    }
}

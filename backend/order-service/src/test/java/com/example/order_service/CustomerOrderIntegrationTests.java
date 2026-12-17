package com.example.order_service;

import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import com.example.order_service.client.*;
import com.example.order_service.dto.ProductResponse;
import com.example.order_service.entity.Order;
import com.example.order_service.entity.OrderItem;
import com.example.order_service.repository.OrderRepository;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
class CustomerOrderIntegrationTests {
    @LocalServerPort int port;
    @Autowired OrderRepository orders;
    @MockitoBean ProductClient products;
    @MockitoBean InventoryClient inventory;
    @MockitoBean RabbitTemplate rabbit;
    private final HttpClient http=HttpClient.newHttpClient();
    private final JsonMapper json=new JsonMapper();
    private static final AtomicReference<String> recipient=new AtomicReference<>("Người nhận chuẩn");
    private static final AtomicInteger customerCalls=new AtomicInteger();
    private static final ExecutorService threads=Executors.newCachedThreadPool();
    private static final HttpServer customer=startCustomer();
    private static HttpServer startCustomer() {
        try {
            var server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
            server.setExecutor(threads);
            server.createContext("/api/customers/",exchange->{
                customerCalls.incrementAndGet();
                String[] parts=exchange.getRequestURI().getPath().split("/");
                long id=Long.parseLong(parts[3]); int status=200; String body;
                if(id==404 || (parts.length>4 && parts[5].equals("21"))) {status=404;body="{\"message\":\"private database details\"}";}
                else if(id==503) {status=503;body="{\"message\":\"password=private-secret\"}";}
                else if(id==7) {body="{broken";}
                else if(parts.length==4) {
                    if(id==6) try{Thread.sleep(5500);}catch(InterruptedException e){Thread.currentThread().interrupt();}
                    body="{\"id\":"+(id==11?12:id)+",\"fullName\":\"Khách chuẩn\",\"phone\":\"0900000001\",\"email\":null,\"active\":"+(id!=2)+"}";
                } else {
                    long address=Long.parseLong(parts[5]);
                    String name=address==30?"A".repeat(150):address==31?"A".repeat(151):recipient.get();
                    String street=address==30?"B".repeat(255):"123 Đường A";
                    String ward=address==30?"C".repeat(100):"Bến Thành";
                    String province=address==30?"D".repeat(100):"TP. Hồ Chí Minh";
                    body="{\"id\":"+address+",\"customerId\":"+(address==20?2:id)+",\"recipientName\":\""+name+"\",\"phone\":\""+(address==32?"bad-phone":"0900000002")+"\",\"addressLine\":\""+street+"\",\"ward\":\""+ward+"\",\"province\":\""+province+"\"}";
                }
                byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type","application/json;charset=UTF-8");
                try{exchange.sendResponseHeaders(status,bytes.length);exchange.getResponseBody().write(bytes);}finally{exchange.close();}
            });
            server.start();return server;
        }catch(Exception e){throw new IllegalStateException(e);}
    }
    @DynamicPropertySource static void customerUrl(DynamicPropertyRegistry r) {
        r.add("services.customer.url",()->"http://127.0.0.1:"+customer.getAddress().getPort());
    }
    @AfterAll static void stop(){customer.stop(0);threads.shutdownNow();}
    @BeforeEach void prepare(){
        orders.deleteAll();recipient.set("Người nhận chuẩn");customerCalls.set(0);
        when(products.getById(1L)).thenReturn(new ProductResponse(1L,"Điện thoại A",new BigDecimal("100"),null,true));
        clearInvocations(products,inventory,rabbit); // bỏ lời gọi khởi tạo hạ tầng trước mỗi ca nghiệp vụ
    }
    private String body(long customerId,long addressId){return "{\"customerId\":"+customerId+",\"addressId\":"+addressId+",\"customerName\":\"Tên tự sửa\",\"phone\":\"0909999999\",\"address\":\"Địa chỉ tự sửa\",\"note\":\"Ghi chú\",\"items\":[{\"productId\":1,\"quantity\":2}]}";}
    private HttpResponse<String> call(String method,String path,String body)throws Exception{
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:"+port+"/api/orders"+path))
                .header("Content-Type","application/json").method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body))
                .build(),HttpResponse.BodyHandlers.ofString());
    }
    private JsonNode tree(HttpResponse<String> r){return json.readTree(r.body());}
    private long create(long customerId,long addressId)throws Exception{
        var r=call("POST","",body(customerId,addressId));assertEquals(201,r.statusCode(),r.body());return tree(r).get("id").asLong();
    }
    private void rejects(long customerId,long addressId,int status)throws Exception{
        var r=call("POST","",body(customerId,addressId));assertEquals(status,r.statusCode(),r.body());
        assertTrue(tree(r).has("message"));assertFalse(r.body().contains("private-secret"));
        assertFalse(r.body().contains("private database"));assertEquals(0,orders.count());
        verifyNoInteractions(products,inventory,rabbit);
    }
    @Test void storesVerifiedIdsAndAddressSnapshotIgnoringSpoofedRecipient()throws Exception{
        long id=create(1,10);var detail=tree(call("GET","/"+id,null));
        assertEquals(1,detail.get("customerId").asLong());assertEquals(10,detail.get("addressId").asLong());
        assertEquals("Người nhận chuẩn",detail.get("customerName").asText());
        assertEquals("0900000002",detail.get("phone").asText());
        assertEquals("123 Đường A, Bến Thành, TP. Hồ Chí Minh",detail.get("address").asText());
        verify(inventory).reserve(any());
        recipient.set("Người nhận đã đổi");int calls=customerCalls.get();
        assertEquals(200,call("PATCH","/"+id+"/status","{\"status\":\"CANCELLED\"}").statusCode());
        detail=tree(call("GET","/"+id,null));assertEquals("Người nhận chuẩn",detail.get("customerName").asText());
        assertEquals(calls,customerCalls.get());verify(inventory).checkCancellation(id);
    }
    @Test void inactiveCustomerCannotPlaceOrder()throws Exception{rejects(2,10,409);}
    @Test void missingCustomerOrAddressCannotPlaceOrder()throws Exception{
        rejects(404,10,404);rejects(1,21,404);
    }
    @Test void foreignAddressIsRejectedEvenIfUpstreamReturns200()throws Exception{rejects(1,20,502);}
    @Test void customerFailureAndTimeoutAreSafeAndDoNotReserve()throws Exception{
        rejects(503,10,503);rejects(6,10,503);
    }
    @Test void malformedOrMismatchedCustomerAndAddressDataAreRejected()throws Exception{
        rejects(7,10,502);rejects(11,10,502);rejects(1,31,502);rejects(1,32,502);
    }
    @Test void inputRequiresPositiveCustomerAndAddressIds()throws Exception{
        for(String body:java.util.List.of(body(0,10),body(1,0),body(1,10).replace("\"customerId\":1,",""),body(1,10).replace("\"addressId\":10,",""))){
            var r=call("POST","",body);assertEquals(400,r.statusCode(),r.body());
        }
        assertEquals(0,customerCalls.get());assertEquals(0,orders.count());verifyNoInteractions(products,inventory,rabbit);
    }
    @Test void fullCustomerAddressLimitsFitOrderSchema()throws Exception{
        var detail=tree(call("GET","/"+create(1,30),null));
        assertEquals(150,detail.get("customerName").asText().length());assertEquals(459,detail.get("address").asText().length());
    }
    @Test void legacyOrdersRemainReadableAndCancellableWithoutCustomerLookup()throws Exception{
        var old=new Order();old.setCustomerName("Khách cũ");old.setPhone("0901234567");old.setAddress("Địa chỉ snapshot cũ");old.setTotalAmount(new BigDecimal("100"));
        var item=new OrderItem();item.setProductId(1L);item.setProductName("Điện thoại cũ");item.setUnitPrice(new BigDecimal("100"));item.setQuantity(1);old.getItems().add(item);
        long id=orders.saveAndFlush(old).getId();var detail=tree(call("GET","/"+id,null));
        assertTrue(detail.get("customerId").isNull());assertTrue(detail.get("addressId").isNull());
        assertEquals("Khách cũ",detail.get("customerName").asText());
        assertEquals(200,call("PATCH","/"+id+"/status","{\"status\":\"CANCELLED\"}").statusCode());
        assertEquals(0,customerCalls.get());verify(inventory).checkCancellation(id);
    }
}

# Tacheles Client

Records what happened in your application, such as "invoice approved" or "export finished", so that [Tacheles](https://tacheleshq.com) can show which features your customers use.

- **Your events stay with you.** They go into your own MongoDB or to your own code. This library sends nothing to anyone else.
- **An open standard.** Every event follows [CloudEvents](https://cloudevents.io), so other programs can read it too.
- **Your users don't wait.** Events are stored in the background. If the database is down, your application goes on, and the log says how many events were lost.

This library is open source. Tacheles itself is a commercial product, and you don't need it to use the library.

## Do you need it?

Not if your application already stores who did what and when. Tacheles can read existing events. You can also write events without this library, because any program that follows the standard will do.

## Spring Boot

> The first version, 0.1.0, is not on Maven Central yet. It follows soon.

```xml
<dependency>
    <groupId>dev.jbaby.tacheles</groupId>
    <artifactId>tacheles-spring-boot-starter</artifactId>
    <version>0.1.0</version>
</dependency>
```

Nothing is stored until you turn it on:

```properties
tacheles.client.enabled=true
tacheles.client.uri=${EVENTS_URI}
tacheles.client.collection=events
```

Then record an event after the action has succeeded:

```java
@Service
class Invoices {

    private static final EventSource INVOICES = new EventSource("/invoices");
    private static final EventType APPROVED = new EventType("invoice.approved");

    private final TachelesClient tacheles;

    Invoices(TachelesClient tacheles) {
        this.tacheles = tacheles;
    }

    void approve(Invoice invoice, User user) {
        // … approve the invoice, then:
        tacheles.event(INVOICES, APPROVED)
            .id(new EventId("approval-" + invoice.number()))
            .customer(new EventCustomer(user.customerId()))
            .user(new EventUser(user.id()))
            .record();
    }
}
```

Every value has a type of its own, so the compiler notices when the customer and the user are mixed up. Only the source and the type are required.

| Value | Meaning |
| --- | --- |
| `EventSource` | The part of your application |
| `EventType` | What happened |
| `EventId` | Identifies the event together with the source. Use one you already have, so that an event sent twice counts once. Without one, it gets a random ID |
| `EventCustomer`, `EventUser` | The customer and the user. Use IDs rather than names or email addresses |
| `ApplicationVersion` | The version of your application |
| `time(…)` | When it happened. Without it, the moment of recording |

A blank value is refused with an exception. If a customer or a user can be missing, for example for an administrator, use `EventCustomer.ofNullable(…)`.

| Setting | Default | Meaning |
| --- | --- | --- |
| `tacheles.client.enabled` | `false` | Whether events are stored |
| `tacheles.client.uri` | | Connection string that names the database. It holds the password, so supply it as a secret |
| `tacheles.client.collection` | | Collection for the events |
| `tacheles.client.queue-capacity` | `1000` | How many events may wait. Further ones are lost and counted |
| `tacheles.client.timeout` | `5s` | How long storing an event may take, and how long the application waits for queued events when it stops |

The starter uses its own connection and leaves the MongoDB client of your application alone. The [sample](sample/src/main/java/dev/jbaby/tacheles/sample) is a small application that you can run.

## Prepare MongoDB

Create the index that refuses a second copy of an event, and use an account that may only insert into this collection:

```js
db.events.createIndex({source: 1, id: 1}, {unique: true})
```

## Plain Java

Use `dev.jbaby.tacheles:tacheles-client` and add `org.mongodb:mongodb-driver-sync` yourself:

```java
var store = MongoEventPublisher.connect(uri, "events", Duration.ofSeconds(5));
try (var publisher = new BackgroundPublisher(store, 1000, Duration.ofSeconds(5))) {
    var tacheles = new TachelesClient(publisher);
    tacheles.event(new EventSource("/invoices"), new EventType("invoice.approved"))
        .customer(new EventCustomer("10044")).user(new EventUser("17")).record();
}
```

## Another database

The library itself writes to MongoDB only. For any other destination, implement `EventPublisher`, which has one method. In Spring Boot, declare it as a bean, and it replaces the built-in one. For PostgreSQL:

```java
@Bean
EventPublisher events(JdbcTemplate jdbc) {
    return event -> jdbc.update("insert into events (source, id, type, happened_at, customer_id, user_id) "
            + "values (?, ?, ?, ?, ?, ?) on conflict do nothing",
        event.source().value(), event.id().value(), event.type().value(), event.time().atOffset(ZoneOffset.UTC),
        event.customer() == null ? null : event.customer().value(), event.user() == null ? null : event.user().value());
}
```

This one runs in the transaction of the caller, so an action and its event are stored together or not at all.

## The official SDK of CloudEvents

If you already build events with the [Java SDK of CloudEvents](https://github.com/cloudevents/sdk-java), pass them to `CloudEventClient`. Name the customer and the user in the extensions `tenantid` and `actorid`. The data of the event is not stored.

## Good to know

- **Delivery is best effort.** With the built-in publisher, events can be lost when the process ends suddenly or the database is away for long. If every event counts, store it in the transaction of the action, as shown above.
- **Personal data:** store IDs instead of names, and leave out what nobody needs.

| Tacheles Client | Java | Spring Boot |
| --- | --- | --- |
| 0.1 | 17 or later | 3.5 and 4.2 |

Until version 1.0, names can still change between versions.

## Questions and problems

Please [open an issue](https://github.com/danielbartl/tacheles-client/issues). I answer when I have time. Report a security problem to hello@danielbartl.com instead, so that it isn't public before it's fixed.

## Build it

`mvn verify` needs Java 17 and Docker, because the sample is tested with a real MongoDB.

[Apache License 2.0](LICENSE). The name Tacheles is not part of the license.

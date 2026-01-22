# Protocol description

This client-server protocol describes the following scenarios:
- Setting up a connection between client and server.
- Broadcasting a message to all connected clients.
- Periodically sending heartbeat to connected clients.
- Disconnection from the server.
- Handling invalid messages.

In the description below, `C -> S` represents a message from the client `C` is sent to server `S`. When applicable, `C` is extended with a number to indicate a specific client, e.g., `C1`, `C2`, etc. The keyword `others` is used to indicate all other clients except for the client who made the request. Messages can contain a JSON body. Text shown between `<` and `>` are placeholders.

The protocol follows the formal JSON specification, RFC 8259, available on https://www.rfc-editor.org/rfc/rfc8259.html

All messages may end using Linux line endings (\n) or windows line endings (\r\n) and client and server should interpret both cases as valid messages.

# 1. Establishing a connection

The client first sets up a socket connection to which the server responds with a welcome message. The client supplies a username on which the server responds with an OK if the username is accepted or an ERROR with a number in case of an error.
_Note:_ A username may only consist of characters, numbers, and underscores ('_') and has a length between 3 and 14 characters.

## 1.1 Happy flow

Client sets up the connection with server.
```
S -> C: HI {"version": "<server version number>"}
```
- `<server version number>`: the semantic version number of the server.

After a while when the client logs the user in:
```
C -> S: LOGON {"username":"<username>"}
S -> C: LOGON_RESP {"status":"OK"}
```

- `<username>`: the username of the user that needs to be logged in.

To other clients (Only applicable when working on Level 2):
```
S -> others: JOINED {"username":"<username>"}
```

## 1.2 Unhappy flow
```
S -> C: LOGON_RESP {"status":"ERROR", "code":<error code>}
```      
Possible `<error code>`:

| Error code | Description                              |
|------------|------------------------------------------|
| 5000       | User with this name already exists       |
| 5001       | Username has an invalid format or length |      
| 5002       | Already logged in                        |

# 2. Broadcast message

Sends a message from a client to all other clients. The sending client does not receive the message itself but gets a confirmation that the message has been sent.

## 2.1 Happy flow

```
C -> S: BROADCAST_REQ {"message":"<message>"}
S -> C: BROADCAST_RESP {"status":"OK"}
```
- `<message>`: the message that must be sent.

Other clients receive the message as follows:
```
S -> others: BROADCAST {"username":"<username>","message":"<message>"}   
```   
- `<username>`: the username of the user that is sending the message.

## 2.2 Unhappy flow

```
S -> C: BROADCAST_RESP {"status": "ERROR", "code": <error code>}
```
Possible `<error code>`:

| Error code | Description            |
|------------|------------------------|
| 6000       | User is not logged in  |

# 3. Heartbeat message

Sends a ping message to the client to check whether the client is still active. The receiving client should respond with a pong message to confirm it is still active. If after 3 seconds no pong message has been received by the server, the connection to the client is closed. Before closing, the client is notified with a HANGUP message, with reason code 7000.

The server sends a ping message to a client every 10 seconds. The first ping message is send to the client 10 seconds after the client is logged in.

When the server receives a PONG message while it is not expecting one, a PONG_ERROR message will be returned.

## 3.1 Happy flow

```
S -> C: PING
C -> S: PONG
```     

## 3.2 Unhappy flow

```
S -> C: HANGUP {"reason": <reason code>}
[Server disconnects the client]
```      
Possible `<reason code>`:

| Reason code | Description      |
|-------------|------------------|
| 7000        | No pong received |    

```
S -> C: PONG_ERROR {"code": <error code>}
```
Possible `<error code>`:

| Error code | Description         |
|------------|---------------------|
| 8000       | Pong without ping   |    

# 4. Termination of the connection

When the connection needs to be terminated, the client sends a bye message. This will be answered (with a BYE_RESP message) after which the server will close the socket connection.

## 4.1 Happy flow
```
C -> S: BYE
S -> C: BYE_RESP {"status":"OK"}
[Server closes the socket connection]
```

Other, still connected clients, clients receive:
```
S -> others: LEFT {"username":"<username>"}
```

## 4.2 Unhappy flow

- None

# 5. Invalid message header

If the client sends an invalid message header (not defined above), the server replies with an unknown command message. The client remains connected.

Example:
```
C -> S: MSG This is an invalid message
S -> C: UNKNOWN_COMMAND
```

# 6. Invalid message body

If the client sends a valid message, but the body is not valid JSON, the server replies with a pars error message. The client remains connected.

Example:
```
C -> S: BROADCAST_REQ {"aaaa}
S -> C: PARSE_ERROR
```

# 7. Request list of connected users

Returns the list of currently logged-in users.

## 7.1 Happy flow

C -> S: USERS_REQ
S -> C: USERS_RESP {"status":"OK","users":["<username1>","<username2>"]}


- `users`: JSON array containing usernames of connected/logged-in users.

## 7.2 Unhappy flow

S -> C: USERS_RESP {"status":"ERROR","code":<error code>}


Possible `<error code>`:

| Error code | Description           |
|------------|-----------------------|
| 6000       | User is not logged in |


# 8. Private message

Sends a message from one user to exactly one other connected user.

## 8.1 Happy flow

C -> S: PRIVATE_REQ {"to":"<username>","message":"<message>"}
S -> C: PRIVATE_RESP {"status":"OK"}


The receiving user receives:

S -> C2: PRIVATE {"from":"<username>","message":"<message>"}


- `to`: username of the receiver.
- `from`: username of the sender.
- `<message>`: the message that must be sent.

## 8.2 Unhappy flow

S -> C: PRIVATE_RESP {"status":"ERROR","code":<error code>}


Possible `<error code>`:

| Error code | Description                  |
|------------|------------------------------|
| 6000       | User is not logged in        |
| 6101       | Invalid request (missing fields) |
| 6102       | Target user does not exist   |


# 9. Heads or tails game

Two users can play a heads-or-tails game. One user starts the game by selecting an opponent. After the game is started, both users can send guesses. The server broadcasts game updates to both players.

## 9.1 Start game happy flow

C -> S: GAME_START_REQ {"opponent":"<username>"}
S -> C: GAME_START_RESP {"status":"OK"}
S -> C1: GAME_STARTED {"opponent":"<username2>"}
S -> C2: GAME_STARTED {"opponent":"<username1>"}


- `opponent`: username of the opponent.

## 9.2 Start game unhappy flow

S -> C: GAME_START_RESP {"status":"ERROR","code":<error code>,"message":"<message>"}


Possible `<error code>`:

| Error code | Description                        |
|------------|------------------------------------|
| 6210       | User is not logged in              |
| 6201       | Invalid opponent / user does not exist |
| 6202       | Cannot play against yourself       |
| 6203       | Another game is already running    |



## 9.3 Guess happy flow

C -> S: GAME_GUESS_REQ {"choice":"<choice>"}
S -> C: GAME_GUESS_RESP {"status":"OK"}


- `<choice>`: either `HEADS` or `TAILS`.

After a guess, both players receive updates:

S -> C: GAME_UPDATE { ... }
S -> C2: GAME_UPDATE { ... }


## 9.4 Guess unhappy flow

S -> C: GAME_GUESS_RESP {"status":"ERROR","code":<error code>,"message":"<message>"}


Possible `<error code>`:

| Error code | Description               |
|------------|---------------------------|
| 6210       | User is not logged in     |
| 6211       | Missing choice            |
| 6212       | Invalid choice (use HEADS or TAILS)         |


## 9.5 Game updates

The server sends game updates to both players.

S -> C: GAME_UPDATE {"type":"<type>","code":<code>,"message":"<message>","coin":"<coin>","pointTo":"<username>","winner":"<username>","scoreA":<score>,"scoreB":<score>}


- `type` can be:
    - `WAITING` (waiting for opponent guess) {"type":"WAITING","message":"Waiting for opponent guess"}
    - `RETRY` (both chose the same, guess again) {"type":"RETRY","message":"Both chose the same. Please guess again."}
    - `ROUND` (round completed)
    - `OVER` (game completed)
    - `ERROR` (game error update)


# 10. File transfer

A user can offer a file to another user. The receiving user can accept or reject the offer. After acceptance, the actual transfer happens via a separate socket connection.

## 10.1 Offer happy flow

Sender offers a file:

C1 -> S: FILE_OFFER_REQ {"to":"<username>","filename":"<filename>","size":<size>,"sha256":"<sha256>"}
S -> C1: FILE_OFFER_RESP {"status":"OK","transferId":"<transferId>"}
S -> C2: FILE_OFFERED {"from":"<username>","transferId":"<transferId>","filename":"<filename>","size":<size>,"sha256":"<sha256>"}


- `size`: file size in bytes.
- `sha256`: SHA-256 checksum of the file content, hex encoded.
- `transferId`: unique identifier for this transfer.



## 10.2 Offer unhappy flow

S -> C1: FILE_OFFER_RESP {"status":"ERROR","code":<error code>}


Possible `<error code>`:

| Error code | Description                  |
|------------|------------------------------|
| 6000       | User is not logged in        |
| 9000       | Target user does not exist   |
| 9001       | Invalid offer request        |

## 10.3 Accept happy flow

Receiver accepts:

C2 -> S: FILE_ACCEPT_REQ {"transferId":"<transferId>"}
S -> C2: FILE_ACCEPT_RESP {"status":"OK"}
S -> C1: FILE_ACCEPTED {"transferId":"<transferId>","by":"<username>"}


## 10.4 Reject happy flow

Receiver rejects:

C2 -> S: FILE_REJECT_REQ {"transferId":"<transferId>","reason":"<reason>"}
S -> C2: FILE_REJECT_RESP {"status":"OK"}
S -> C1: FILE_REJECTED {"transferId":"<transferId>","by":"<username>","reason":"<reason>"}


## 10.5 Accept/Reject unhappy flow

S -> C2: FILE_ACCEPT_RESP {"status":"ERROR","code":<error code>}
S -> C2: FILE_REJECT_RESP {"status":"ERROR","code":<error code>}


Possible `<error code>`:

| Error code | Description                             |
|------------|-----------------------------------------|
| 6000       | User is not logged in                   |
| 9003       | Unknown transferId                      |
| 9004       | Not allowed (you are not the receiver)  |
| 9005       | Invalid transfer state                  |

## 10.6 Separate socket transfer

After acceptance, the server sends connection information to both users:

S -> C1: FILE_TRANSFER_READY {"transferId":"<transferId>","host":"<host>","port":<port>,"token":"<token>","role":"UPLOAD"}
S -> C2: FILE_TRANSFER_READY {"transferId":"<transferId>","host":"<host>","port":<port>,"token":"<token>","role":"DOWNLOAD"}


Then both clients connect to the file socket:


C -> FileSocket: FILE_SOCKET_HELLO {"transferId":"<transferId>","token":"<token>"}

After `FILE_SOCKET_HELLO`, the raw file bytes are sent over the socket.
The receiver verifies the SHA-256 checksum matches the offered `sha256`.

After transfer completion, both users receive:

S -> C1: FILE_DONE {"transferId":"<transferId>"}
S -> C2: FILE_DONE {"transferId":"<transferId>"}

If the transfer fails, both users receive:

S -> C1: FILE_FAILED {"transferId":"<transferId>","reason":"<reason>"}
S -> C2: FILE_FAILED {"transferId":"<transferId>","reason":"<reason>"}


Possible `<reason>` values:
- `TRANSFER_ABORTED`
- `CHECKSUM_MISMATCH`


package proiect.sma;

import jade.core.Agent;
import jade.domain.DFService;
import jade.domain.FIPAAgentManagement.DFAgentDescription;
import jade.domain.FIPAAgentManagement.ServiceDescription;
import jade.domain.FIPAException;
import jade.lang.acl.ACLMessage;
import jade.lang.acl.MessageTemplate;
import jade.proto.ContractNetResponder;
import jade.domain.FIPANames;

import java.util.*;
import java.util.concurrent.LinkedBlockingQueue;

public class AgentIndustrial extends Agent {
    private Map<String, Integer> operationCosts = new HashMap<>();
    private LinkedBlockingQueue<Task> executionQueue = new LinkedBlockingQueue<>();
    private int totalQueueTime = 0;

    private static class Task {
        String operation;
        String clientName;
        int cost;

        Task(String operation, String clientName, int cost) {
            this.operation = operation;
            this.clientName = clientName;
            this.cost = cost;
        }
    }

    @Override
    protected void setup() {
        Object[] args = getArguments();
        if (args != null && args.length >= 2) {
            String[] ops = args[0].toString().split("/");
            String[] times = args[1].toString().split("/");
            for (int i = 0; i < ops.length; i++) {
                operationCosts.put(ops[i].trim(), Integer.parseInt(times[i].trim()));
            }
        } else {
            System.out.println("[" + getLocalName() + "] Eroare: Lipsesc argumentele de configurare (operatii si timpi)!");
            doDelete();
            return;
        }

        System.out.println("[" + getLocalName() + "] Pornit cu operatiile: " + operationCosts.keySet());

        DFAgentDescription dfd = new DFAgentDescription();
        dfd.setName(getAID());
        ServiceDescription sd = new ServiceDescription();
        sd.setType("3d-printing-resource");
        sd.setName(getLocalName());
        dfd.addServices(sd);
        try {
            DFService.register(this, dfd);
        } catch (FIPAException fe) {
            fe.printStackTrace();
        }

        startExecutionEngine();

        MessageTemplate template = ContractNetResponder.createMessageTemplate(FIPANames.InteractionProtocol.FIPA_CONTRACT_NET);

        addBehaviour(new ContractNetResponder(this, template) {
            @Override
            protected ACLMessage handleCfp(ACLMessage cfp) {
                String requestedOp = cfp.getContent().trim();
                System.out.println("[" + getLocalName() + "] CFP primit de la " + cfp.getSender().getLocalName() + " pentru: " + requestedOp);

                ACLMessage msg = cfp.createReply();
                
                if (operationCosts.containsKey(requestedOp)) {
                    int opCost = operationCosts.get(requestedOp);
                    int proposedCost = totalQueueTime + opCost; 
                    
                    msg.setPerformative(ACLMessage.PROPOSE);
                    msg.setContent(String.valueOf(proposedCost));
                    System.out.println("[" + getLocalName() + "] Propunere cost trimisa: " + proposedCost);
                } else {
                    msg.setPerformative(ACLMessage.REFUSE);
                    msg.setContent("Operatie nesuportata");
                    System.out.println("[" + getLocalName() + "] Refuz trimis (operatie nesuportata).");
                }
                return msg;
            }

            @Override
            protected ACLMessage handleAcceptProposal(ACLMessage cfp, ACLMessage propose, ACLMessage accept) {
                String requestedOp = cfp.getContent().trim();
                int opCost = operationCosts.get(requestedOp);

                synchronized (this) {
                    totalQueueTime += opCost;
                    executionQueue.add(new Task(requestedOp, cfp.getSender().getLocalName(), opCost));
                }

                System.out.println("[" + getLocalName() + "] Propunere ACCEPTATA pentru " + requestedOp + ". Incarcare totala: " + totalQueueTime + "s");

                ACLMessage inform = accept.createReply();
                inform.setPerformative(ACLMessage.INFORM);
                inform.setContent("Alocat cu succes");
                return inform;
            }

            @Override
            protected void handleRejectProposal(ACLMessage cfp, ACLMessage propose, ACLMessage reject) {
                System.out.println("[" + getLocalName() + "] Propunere respinsa de client.");
            }
        });
    }

    private void startExecutionEngine() {
        new Thread(() -> {
            try {
                while (true) {
                    Task currentTask = executionQueue.take();
                    System.out.println("[" + getLocalName() + "] Incepe executia operatiei: " + currentTask.operation + " pentru client: " + currentTask.clientName);
                    
                    Thread.sleep(currentTask.cost * 1000L);
                    
                    synchronized (this) {
                        totalQueueTime -= currentTask.cost;
                    }
                    System.out.println("[" + getLocalName() + "] Finalizat: " + currentTask.operation + ". Incarcare ramasa: " + totalQueueTime + "s");
                }
            } catch (InterruptedException e) {
                System.out.println("[" + getLocalName() + "] Motorul de executie a fost oprit.");
            }
        }).start();
    }

    @Override
    protected void takeDown() {
        try {
            DFService.deregister(this);
        } catch (FIPAException fe) {
            fe.printStackTrace();
        }
        System.out.println("[" + getLocalName() + "] Resursa oprita.");
    }
}